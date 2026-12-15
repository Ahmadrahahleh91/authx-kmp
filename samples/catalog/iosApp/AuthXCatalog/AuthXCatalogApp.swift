import SwiftUI
import WebKit
import CryptoKit
import Security
import Foundation
import AuthXCatalogShared

@main
struct AuthXCatalogApp: App {
    @StateObject private var bridge = AppAuthBridge(persistSession: true)
    @StateObject private var embeddedDemo = IosEmbeddedDemoRunner()
    var body: some Scene {
        WindowGroup {
            CatalogContent(bridge: bridge, embeddedDemo: embeddedDemo)
                .ignoresSafeArea(.keyboard, edges: .bottom)
                .onOpenURL { url in bridge.handleRedirect(url) }
        }
    }
}

struct CatalogContent: UIViewControllerRepresentable {
    let bridge: AppAuthBridge
    let embeddedDemo: IosEmbeddedDemoRunner
    func makeUIViewController(context: Context) -> UIViewController {
        let controller = CatalogBridgeKt.createAuthXCatalogViewController(bridge: bridge, embeddedDemoRunner: embeddedDemo)
        bridge.presenter = controller
        return controller
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

// Catalog-only public test account. This is not a supported AppAuth transport.
private final class EmbeddedNoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}
final class IosEmbeddedDemoRunner: NSObject, ObservableObject, EmbeddedDemoRunner, WKNavigationDelegate {
    private let fixture = EmbeddedDemoFixture.shared
    private var web: WKWebView?
    private var pending: EmbeddedDemoCallback?
    private var verifier = ""
    private var state = ""
    private var submitted = false
    private var exchanging = false
    private var session: URLSession?
    private var generation = UUID()
    private let noRedirect = EmbeddedNoRedirect()

    private func base64URL(_ data: Data) -> String {
        data.base64EncodedString().replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }
    private func random() -> String? {
        var data = Data(count: 32)
        let status = data.withUnsafeMutableBytes { bytes -> OSStatus in
            guard let base = bytes.baseAddress else { return errSecParam }
            return SecRandomCopyBytes(kSecRandomDefault, bytes.count, base)
        }
        return status == errSecSuccess ? base64URL(data) : nil
    }
    private func trusted(_ url: URL) -> Bool {
        url.scheme == "https" && url.host == "demo.duendesoftware.com" && (url.port == nil || url.port == 443) && url.user == nil && url.password == nil
    }
    private func isCallback(_ url: URL) -> Bool {
        url.scheme == "http" && url.host == "127.0.0.1" && url.port == 7890 &&
            (url.path == "/" || url.path.isEmpty) && url.user == nil && url.password == nil && url.fragment == nil
    }
    private func isLogin(_ url: URL) -> Bool {
        let path = "/" + url.path.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        return trusted(url) && ["/account/login", "/account/login/index"].contains(path)
    }
    func start(username: String, password: String, callback: EmbeddedDemoCallback) {
        cancel()
        guard fixture.accepts(username: username, password: password) else { callback.complete(result: "denied"); return }
        guard let secret = random(), let requestState = random() else { callback.complete(result: "failed"); return }
        verifier = secret; state = requestState
        let challenge = base64URL(Data(SHA256.hash(data: Data(secret.utf8))))
        var parts = URLComponents(string: fixture.origin + "/connect/authorize")!
        parts.queryItems = ["client_id": fixture.clientId, "redirect_uri": fixture.redirectUri,
                            "response_type": "code", "scope": fixture.scopes, "state": state,
                            "code_challenge": challenge, "code_challenge_method": "S256", "prompt": "login"]
            .map { URLQueryItem(name: $0.key, value: $0.value) }
        guard let authorize = parts.url else { callback.complete(result: "failed"); return }
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .nonPersistent()
        config.preferences.javaScriptCanOpenWindowsAutomatically = false
        config.defaultWebpagePreferences.allowsContentJavaScript = true
        let view = WKWebView(frame: .zero, configuration: config)
        web = view; pending = callback
        view.navigationDelegate = self
        // Only the public demo origin may load resources. Fail closed on rule setup failure.
        let rules = #"[{"trigger":{"url-filter":".*"},"action":{"type":"block"}},{"trigger":{"url-filter":"^https://demo\\.duendesoftware\\.com(:443)?/"},"action":{"type":"ignore-previous-rules"}}]"#
        WKContentRuleListStore.default().compileContentRuleList(forIdentifier: "AuthXDuendeDemoOnly", encodedContentRuleList: rules) { [weak self, weak view] list, _ in
            DispatchQueue.main.async {
                guard let self = self, let view = view, self.web === view else { return }
                guard let list = list else { self.finish(view, "failed"); return }
                view.configuration.userContentController.add(list)
                view.load(URLRequest(url: authorize))
            }
        }
    }
    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard webView === web, pending != nil, let url = navigationAction.request.url else { decisionHandler(.cancel); return }
        guard navigationAction.targetFrame?.isMainFrame == true else { decisionHandler(.cancel); return }
        if isCallback(url) { decisionHandler(.cancel); handleCallback(webView, url); return }
        guard trusted(url) else { decisionHandler(.cancel); finish(webView, "provider_page"); return }
        decisionHandler(.allow)
    }
    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        guard webView === web, pending != nil, !exchanging, let url = webView.url else { return }
        if isCallback(url) { handleCallback(webView, url); return }
        if isLogin(url) {
            guard !submitted else { finish(webView, "provider_page"); return }
            submitted = true
            webView.evaluateJavaScript(fixture.script) { [weak self, weak webView] value, error in
                guard let self = self, let view = webView, self.web === view, !self.exchanging else { return }
                if error != nil || (value as? String) != "submitted" { self.finish(view, "provider_page") }
            }
        } else if !trusted(url) || !url.path.lowercased().hasPrefix("/connect/authorize") {
            finish(webView, "provider_page")
        }
    }
    private func handleCallback(_ view: WKWebView, _ url: URL) {
        guard web === view, pending != nil, !exchanging else { return }
        let query = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
        func single(_ name: String) -> String? {
            let values = query.filter { $0.name == name }
            return values.count == 1 ? values[0].value : nil
        }
        guard single("state") == state else { finish(view, "invalid_redirect"); return }
        if let error = single("error") { finish(view, error == "invalid_scope" ? "invalid_scope" : "provider_page"); return }
        guard submitted, let code = single("code"), !code.isEmpty else { finish(view, "invalid_redirect"); return }
        exchanging = true
        let secret = verifier
        verifier = ""; state = ""
        exchange(view, code: code, secret: secret)
    }
    private func encode(_ value: String) -> String {
        value.addingPercentEncoding(withAllowedCharacters: CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~")) ?? ""
    }
    private func exchange(_ view: WKWebView, code: String, secret: String) {
        let config = URLSessionConfiguration.ephemeral
        config.httpShouldSetCookies = false; config.urlCache = nil
        config.timeoutIntervalForRequest = 12; config.timeoutIntervalForResource = 25
        let session = URLSession(configuration: config, delegate: noRedirect, delegateQueue: nil)
        self.session = session
        let operation = generation
        var request = URLRequest(url: URL(string: fixture.tokenEndpoint)!)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.httpBody = Data(["grant_type": "authorization_code", "client_id": fixture.clientId,
                                 "redirect_uri": fixture.redirectUri, "code": code, "code_verifier": secret]
            .map { encode($0.key) + "=" + encode($0.value) }.joined(separator: "&").utf8)
        session.dataTask(with: request) { [weak self, weak view] data, response, error in
            DispatchQueue.main.async {
                guard let self = self, let view = view, self.web === view, self.generation == operation else { return }
                guard error == nil, (response as? HTTPURLResponse)?.statusCode == 200, let data = data,
                      let json = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                      let type = json["token_type"] as? String, type.lowercased() == "bearer",
                      let token = json["access_token"] as? String, !token.isEmpty else { self.finish(view, "token_failed"); return }
                var api = URLRequest(url: URL(string: self.fixture.apiEndpoint)!)
                api.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
                session.dataTask(with: api) { [weak self, weak view] _, response, error in
                    DispatchQueue.main.async {
                        guard let self = self, let view = view, self.generation == operation else { return }
                        self.finish(view, error == nil && (response as? HTTPURLResponse)?.statusCode == 200 ? "accepted" : "api_failed")
                    }
                }.resume()
            }
        }.resume()
    }
    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        if !exchanging { finish(webView, "failed") }
    }
    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        if !exchanging { finish(webView, "failed") }
    }
    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { finish(webView, "failed") }
    private func finish(_ view: WKWebView, _ result: String) {
        guard view === web, let callback = pending else { return }
        cancel()
        callback.complete(result: result)
    }
    func cancel() {
        generation = UUID(); pending = nil; verifier = ""; state = ""; submitted = false; exchanging = false
        session?.invalidateAndCancel(); session = nil
        let old = web; web = nil
        old?.navigationDelegate = nil; old?.stopLoading()
    }
}
