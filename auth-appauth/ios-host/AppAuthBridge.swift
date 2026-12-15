import Foundation
import UIKit
import SwiftUI
import Security
import AppAuth
import AuthXCatalogShared

// A single encrypted, non-synchronizing Keychain record. No secrets in UserDefaults.
private struct StoredSession: Codable {
    let descriptor: String
    let archive: Data
}
private struct VaultFailure: Error {}
private final class SessionVault {
    private let query: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: (Bundle.main.bundleIdentifier ?? "AuthX") + ".authx.session.v1",
        kSecAttrAccount as String: "active",
        kSecAttrSynchronizable as String: false
    ]
    func read() throws -> StoredSession? {
        var request = query
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(request as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = result as? Data else { throw VaultFailure() }
        return try JSONDecoder().decode(StoredSession.self, from: data)
    }
    func write(_ record: StoredSession) throws {
        let data = try JSONEncoder().encode(record)
        let attrs: [String: Any] = [kSecValueData as String: data,
                                     kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        let status = SecItemUpdate(query as CFDictionary, attrs as CFDictionary)
        if status == errSecItemNotFound {
            var item = query
            attrs.forEach { item[$0.key] = $0.value }
            guard SecItemAdd(item as CFDictionary, nil) == errSecSuccess else { throw VaultFailure() }
        } else if status != errSecSuccess { throw VaultFailure() }
    }
    func clear() throws {
        let status = SecItemDelete(query as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw VaultFailure() }
    }
}

// Don't forward bearer credentials or revocation bodies to another URL via redirects.
private final class NoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

final class AppAuthBridge: NSObject, ObservableObject, NativeAppAuthBridge {
    weak var presenter: UIViewController?
    private var flow: OIDExternalUserAgentSession?
    private var session: OIDAuthState?
    private var descriptor: String?
    private var generation = UUID()
    private let vault = SessionVault()
    private let persistent: Bool
    private let redirectDelegate = NoRedirect()
    private var httpSession: URLSession?
    private func makeHttpSession() -> URLSession {
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 15
        config.timeoutIntervalForResource = 30
        config.httpShouldSetCookies = false
        config.urlCache = nil
        return URLSession(configuration: config, delegate: redirectDelegate, delegateQueue: nil)
    }

    init(persistSession: Bool = true) { self.persistent = persistSession; super.init() }
    deinit { httpSession?.invalidateAndCancel() }

    private func secureURL(_ url: URL?) -> Bool {
        guard let url = url else { return false }
        return url.scheme == "https" && url.host != nil && url.user == nil && url.password == nil && url.fragment == nil
    }
    private func errorCode(_ error: Error?, fallback: String) -> String {
        guard let error = error as NSError? else { return fallback }
        if error.domain == OIDGeneralErrorDomain && (error.code == -3 || error.code == -4) { return "CANCELLED" }
        let oauth = error.userInfo[OIDOAuthErrorResponseErrorKey] as? [String: Any]
        switch oauth?["error"] as? String {
        case "invalid_scope": return "INVALID_SCOPE"
        case "invalid_redirect_uri": return "INVALID_REDIRECT"
        default: return fallback
        }
    }
    private func save(_ state: OIDAuthState) throws {
        guard persistent else { return }
        guard let descriptor = descriptor else { throw VaultFailure() }
        let archive = try NSKeyedArchiver.archivedData(withRootObject: state, requiringSecureCoding: true)
        try vault.write(StoredSession(descriptor: descriptor, archive: archive))
    }
    private func failStorage(_ callback: NativeAuthCallback) {
        session = nil
        try? vault.clear()
        callback.complete(token: nil, errorCode: "STORAGE_FAILED")
    }
    func savedConfiguration(callback: NativeAuthCallback) {
        do { callback.complete(token: persistent ? try vault.read()?.descriptor : nil, errorCode: nil) }
        catch { callback.complete(token: nil, errorCode: "STORAGE_FAILED") }
    }
    func restoreSession(descriptor: String, callback: NativeAuthCallback) {
        if session != nil {
            callback.complete(token: self.descriptor == descriptor ? "true" : nil,
                              errorCode: self.descriptor == descriptor ? nil : "INVALID_CONFIGURATION"); return
        }
        do {
            guard persistent, let record = try vault.read() else {
                self.descriptor = descriptor; callback.complete(token: "false", errorCode: nil); return
            }
            guard record.descriptor == descriptor else { callback.complete(token: nil, errorCode: "INVALID_CONFIGURATION"); return }
            guard let restored = try NSKeyedUnarchiver.unarchivedObject(ofClass: OIDAuthState.self, from: record.archive) else { throw VaultFailure() }
            let parts = descriptor.components(separatedBy: "\n")
            let request = restored.lastAuthorizationResponse.request
            guard parts.count == 4, request.configuration.issuer?.absoluteString == parts[0],
                  request.clientID == parts[1], request.redirectURL?.absoluteString == parts[2],
                  secureURL(request.configuration.authorizationEndpoint), secureURL(request.configuration.tokenEndpoint) else { throw VaultFailure() }
            let expired = restored.lastTokenResponse?.accessTokenExpirationDate.map { $0 <= Date() } ?? false
            let hasRefresh = !(restored.refreshToken ?? "").isEmpty
            guard restored.isAuthorized, !(expired && !hasRefresh),
                  !(restored.lastTokenResponse?.accessToken ?? "").isEmpty || hasRefresh else {
                try vault.clear(); callback.complete(token: "false", errorCode: nil); return
            }
            self.descriptor = descriptor; self.session = restored
            callback.complete(token: "true", errorCode: nil)
        } catch { callback.complete(token: nil, errorCode: "STORAGE_FAILED") }
    }
    func authorize(issuer: String, clientId: String, redirectUri: String, scopes: String, callback: NativeAuthCallback) {
        guard Thread.isMainThread, flow == nil, let presenter = presenter, presenter.viewIfLoaded?.window != nil else {
            callback.complete(token: nil, errorCode: "HOST_UNAVAILABLE"); return
        }
        guard let issuerURL = URL(string: issuer), secureURL(issuerURL), let redirectURL = URL(string: redirectUri) else {
            callback.complete(token: nil, errorCode: "INVALID_CONFIGURATION"); return
        }
        let operation = UUID()
        generation = operation
        descriptor = [issuer, clientId, redirectUri, scopes].joined(separator: "\n")
        OIDAuthorizationService.discoverConfiguration(forIssuer: issuerURL) { [weak self] config, _ in
            DispatchQueue.main.async {
                guard let self = self, self.generation == operation else { return }
                guard let config = config, config.issuer?.absoluteString == issuer,
                      self.secureURL(config.authorizationEndpoint), self.secureURL(config.tokenEndpoint) else {
                    callback.complete(token: nil, errorCode: "DISCOVERY_FAILED"); return
                }
                guard presenter.viewIfLoaded?.window != nil else {
                    callback.complete(token: nil, errorCode: "HOST_UNAVAILABLE"); return
                }
                let request = OIDAuthorizationRequest(configuration: config, clientId: clientId,
                    clientSecret: nil, scopes: scopes.split(separator: " ").map(String.init),
                    redirectURL: redirectURL, responseType: OIDResponseTypeCode, additionalParameters: nil)
                self.flow = OIDAuthState.authState(byPresenting: request, presenting: presenter) { [weak self] state, error in
                    DispatchQueue.main.async {
                        guard let self = self, self.generation == operation else { return }
                        self.flow = nil
                        guard error == nil, let state = state,
                              let token = state.lastTokenResponse?.accessToken, !token.isEmpty else {
                            callback.complete(token: nil, errorCode: self.errorCode(error, fallback: "AUTHORIZATION_FAILED")); return
                        }
                        do { try self.save(state); self.session = state; callback.complete(token: nil, errorCode: nil) }
                        catch { self.failStorage(callback) }
                    }
                }
            }
        }
    }
    func freshAccessToken(callback: NativeAuthCallback) { refresh(force: false, callback: callback) }
    func forceRefresh(callback: NativeAuthCallback) { refresh(force: true, callback: callback) }
    private func refresh(force: Bool, callback: NativeAuthCallback) {
        guard let session = session else { callback.complete(token: nil, errorCode: "NO_SESSION"); return }
        if force {
            guard !(session.refreshToken ?? "").isEmpty else { callback.complete(token: nil, errorCode: "UNSUPPORTED_OPERATION"); return }
            session.setNeedsTokenRefresh()
        }
        let operation = generation
        session.performAction { [weak self] accessToken, _, error in
            DispatchQueue.main.async {
                guard let self = self, self.generation == operation else { return }
                guard error == nil, let token = accessToken, !token.isEmpty else {
                    let expired = (error as NSError?)?.domain == OIDOAuthTokenErrorDomain || !session.isAuthorized ||
                        ((session.refreshToken ?? "").isEmpty && (session.lastTokenResponse?.accessTokenExpirationDate.map { $0 <= Date() } ?? false))
                    if expired {
                        self.session = nil
                        do { if self.persistent { try self.vault.clear() } }
                        catch { callback.complete(token: nil, errorCode: "STORAGE_FAILED"); return }
                    }
                    callback.complete(token: nil, errorCode: expired ? "SESSION_EXPIRED" : "TOKEN_FAILED"); return
                }
                do { try self.save(session); callback.complete(token: token, errorCode: nil) }
                catch { self.failStorage(callback) }
            }
        }
    }
    private func revocationURL(_ active: OIDAuthState) -> URL? {
        guard let raw = active.lastAuthorizationResponse.request.configuration.discoveryDocument?.discoveryDictionary["revocation_endpoint"] as? String,
              let url = URL(string: raw), secureURL(url) else { return nil }
        return url
    }
    func sessionMetadata() -> String {
        guard let active = session else { return "0|0||0|0" }
        let config = active.lastAuthorizationResponse.request.configuration
        let expiry = active.lastTokenResponse?.accessTokenExpirationDate.map { String(Int64($0.timeIntervalSince1970 * 1000)) } ?? ""
        let canEnd = secureURL(config.endSessionEndpoint) && !(active.lastTokenResponse?.idToken ?? "").isEmpty
        return [persistent ? "1" : "0", (active.refreshToken ?? "").isEmpty ? "0" : "1", expiry, canEnd ? "1" : "0", revocationURL(active) != nil ? "1" : "0"].joined(separator: "|")
    }
    func endSession(redirectUri: String, callback: NativeAuthCallback) {
        guard let active = session else { callback.complete(token: nil, errorCode: "NO_SESSION"); return }
        let config = active.lastAuthorizationResponse.request.configuration
        guard secureURL(config.endSessionEndpoint), let hint = active.lastTokenResponse?.idToken, !hint.isEmpty,
              let redirect = URL(string: redirectUri), let presenter = presenter,
              presenter.viewIfLoaded?.window != nil, flow == nil,
              let agent = OIDExternalUserAgentIOS(presenting: presenter) else {
            callback.complete(token: nil, errorCode: "UNSUPPORTED_OPERATION"); return
        }
        let request = OIDEndSessionRequest(configuration: config, idTokenHint: hint, postLogoutRedirectURL: redirect, additionalParameters: nil)
        let operation = UUID(); generation = operation
        flow = OIDAuthorizationService.present(request, externalUserAgent: agent, callback: { [weak self] response, error in
            DispatchQueue.main.async {
                guard let self = self, self.generation == operation else { return }
                self.flow = nil
                guard error == nil, let response = response, response.state == request.state else {
                    callback.complete(token: nil, errorCode: self.errorCode(error, fallback: "LOGOUT_FAILED")); return
                }
                callback.complete(token: nil, errorCode: nil)
            }
        })
    }
    private func encode(_ string: String) -> String {
        string.addingPercentEncoding(withAllowedCharacters: CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~")) ?? ""
    }
    private func http(_ request: URLRequest, completion: @escaping (Int?) -> Void) {
        let session = httpSession ?? makeHttpSession()
        httpSession = session
        session.dataTask(with: request) { _, response, error in
            let status = error == nil ? (response as? HTTPURLResponse)?.statusCode : nil
            DispatchQueue.main.async { completion(status) }
        }.resume()
    }
    func revokeTokens(callback: NativeAuthCallback) {
        guard let active = session else { callback.complete(token: nil, errorCode: "NO_SESSION"); return }
        guard let url = revocationURL(active) else { callback.complete(token: nil, errorCode: "UNSUPPORTED_OPERATION"); return }
        let client = active.lastAuthorizationResponse.request.clientID
        let pairs: [(String, String)] = [(active.refreshToken, "refresh_token"), (active.lastTokenResponse?.accessToken, "access_token")].compactMap { token, type in
            guard let token = token, !token.isEmpty else { return nil }; return (token, type)
        }
        guard !pairs.isEmpty else { callback.complete(token: nil, errorCode: "NO_SESSION"); return }
        func next(_ index: Int, _ failed: Bool) {
            if index == pairs.count { callback.complete(token: nil, errorCode: failed ? "REVOCATION_FAILED" : nil); return }
            let (token, type) = pairs[index]
            var request = URLRequest(url: url)
            request.httpMethod = "POST"
            request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
            request.httpBody = "token=\(encode(token))&token_type_hint=\(encode(type))&client_id=\(encode(client))".data(using: .utf8)
            http(request) { status in next(index + 1, failed || status != 200) }
        }
        next(0, false)
    }
    func protectedGet(url: String, callback: NativeAuthCallback) {
        guard let url = URL(string: url), secureURL(url) else { callback.complete(token: nil, errorCode: "INVALID_CONFIGURATION"); return }
        freshAccessToken(callback: ForwardCallback { [weak self] token, error in
            guard let self = self else { callback.complete(token: nil, errorCode: "HOST_UNAVAILABLE"); return }
            guard error == nil, let token = token else { callback.complete(token: nil, errorCode: error ?? "TOKEN_FAILED"); return }
            var request = URLRequest(url: url); request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            self.http(request) { status in callback.complete(token: status.map(String.init), errorCode: status == nil ? "API_FAILED" : nil) }
        })
    }
    func cancelOperation() {
        generation = UUID(); let current = flow; flow = nil; current?.cancel()
    }
    func clearSession(callback: NativeAuthCallback) {
        cancelOperation(); session = nil; descriptor = nil
        do { if persistent { try vault.clear() }; callback.complete(token: nil, errorCode: nil) }
        catch { callback.complete(token: nil, errorCode: "STORAGE_FAILED") }
    }
    func handleRedirect(_ url: URL) {
        guard let current = flow else { return }
        do { try current.resumeExternalUserAgentFlow(url); flow = nil }
        catch { /* unrelated/stale redirect */ }
    }
}
private final class ForwardCallback: NSObject, NativeAuthCallback {
    let action: (String?, String?) -> Void
    init(_ action: @escaping (String?, String?) -> Void) { self.action = action }
    func complete(token: String?, errorCode: String?) { action(token, errorCode) }
}
