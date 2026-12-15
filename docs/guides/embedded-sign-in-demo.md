# Embedded sign-in — live public Duende demo

This optional catalog experiment is **not a production AppAuth transport or a production OIDC identity session**. It is fixed to the public Duende test account and verifies live OAuth access by exchanging an authorization code and calling the protected API. It does not consume ID-token claims or assert a validated OIDC identity, does not export tokens, and does not modify the regular AuthX session.

## Configuration

| Parameter | Value |
| --- | --- |
| Issuer | `https://demo.duendesoftware.com` |
| Client ID | `interactive.public` |
| Scope | `openid profile api` |
| Redirect URI | `http://127.0.0.1:7890/` |
| Response type | `code` |
| PKCE | S256, per attempt, cryptographically random verifier |
| Account | public `alice` / `alice` |

The redirect and scopes are taken from the [official Duende console sample](https://github.com/DuendeSoftware/foss/blob/main/identity-model-oidc-client/samples/HttpSysConsoleClient/HttpSysConsoleClient/Program.cs). The account and login form fields are documented in [Duende's login-flow testing article](https://duendesoftware.com/blog/20250603-testing-duende-identityserver-login-flow-with-a-net-10-dotnet-run-appcs). The endpoint and form assumptions are provider-specific and may change.

## Try it

1. Open **Embedded sign-in** in Catalog; use **Fill demo credentials** and press **Sign in**.
2. A platform WebView loads the fixed HTTPS provider authorization endpoint. The only accepted input is the published public account. The actual login form must match the known origin, path and field names; unexpected pages, consent and MFA fail closed. No real credentials should be entered.
3. The native navigation delegate cancels the expected loopback callback before loading it. No local server is required. The callback state must match the attempt. The code is exchanged over HTTPS using the original verifier; token/API HTTP requests do not follow redirects. The Home screen appears only after a bearer access token is returned and the fixed `/api/test` endpoint responds HTTP 200.
4. Token and verifier values are not displayed, logged or saved by AuthX. The token is discarded after the API test. **Sign out** resets the demo UI; this is not token revocation or provider logout. iOS uses a nonpersistent WKWebView store; Android's WebView may retain provider cookies in the catalog's WebView data store (the request uses `prompt=login`).
5. Cancel/back or a 60-second deadline ends the UI operation and destroys/detaches the native WebView. Android's already-running token HTTP request can finish in the background but cannot update a cancelled attempt. iOS invalidates its URLSession.

## Verification

Run `bash scripts/check-embedded-demo.sh` for the isolated Kotlin/JavaScript smoke test. It checks demo configuration, credential restrictions and form-origin guards using a simulated DOM. It does not validate the live provider, the native compilation or WebView execution. Run the catalog on both devices with the correct public account, wrong credentials, offline mode, back while loading, and repeated sign-in. A changed server form, consent prompt or unregistered redirect may prevent successful login; use the official Live sign-in flow for those cases, not a workaround that bypasses consent or TLS checks.

For real users and production OAuth, use AppAuth with the system browser, as required by RFC 8252. For a native username/password form against a first-party service, define a documented HTTPS backend authentication contract. Do not use this demo as a general-purpose credential injection implementation.
