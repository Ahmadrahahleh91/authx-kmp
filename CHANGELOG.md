# Changelog

## 0.1.0-alpha02

- Native persistent AppAuth state: Android Keystore AES-GCM and device-only iOS Keychain.
- Restore completed sessions, forced refresh, redacted session metadata, RP-initiated logout, RFC 7009 token revocation and protected API testing.
- Duende public-client presets, scope checking and simulated restart laboratory.
- Expanded standalone smoke and common tests; full native verification remains pending.

## 0.1.0-alpha01

- Initial independent AuthX KMP source project, based on FormX build and catalog structure.
- Shared client, error resolver, native AppAuth adapter sources, fake engine and optional Compose Material3 UI.
- Android and iOS catalog hosts with sandbox and live provider configuration.
- No production release or secure persistent storage yet.

- Catalog: replace the offline embedded fixture with a fixed Duende public-account experiment, S256 code exchange, callback state checks and protected API verification.
