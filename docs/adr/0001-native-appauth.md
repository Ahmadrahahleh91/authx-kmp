# ADR 0001 — Shared facade over native AppAuth

Status: accepted for alpha.

The core depends only on coroutines; it exposes an injectable AuthEngine. Platform adapters use the upstream AppAuth code flow and native session objects. Compose and Material3 are optional. The common AuthClient serializes operations; state holds no credentials. On iOS, isolate native linkage in a Swift bridge supplied with the project and wired through Xcode SwiftPM. This reduces reliance on evolving direct SwiftPM imports for the first integration spike. The trade-off is a small host integration requirement; Maven-only consumer packaging is a future release gate. No insecure storage fallback or embedded WebView. Secure persistence and verified redirect recovery must be designed and tested before production.
