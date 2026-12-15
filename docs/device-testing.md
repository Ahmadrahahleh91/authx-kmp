# Device testing

Run the catalog on Android and iOS to check native sign-in, redirect handling and session storage. The core smoke tests and JVM tests exercise the shared client with a fake engine. They do not exercise Android Keystore, iOS Keychain, native browser callbacks or a live provider.

## Catalog checklist

1. `./gradlew :authx-testing:jvmTest :samples:catalog:assembleDebug` and `./gradlew :samples:catalog:shared:compileKotlinIosSimulatorArm64`. Xcode: open `samples/catalog/iosApp/AuthXCatalog.xcodeproj`, select simulator, clean/build/run. Validate native signatures and SPM linkage.
2. Sandbox sign-in, force refresh, fake API 200, simulate engine restart, local logout, provider logout, revoke, cancellation and error injection. Verify Sandbox never reaches network.
3. Use Duende Basic preset or your registered test public native client. Confirm browser login, actual authorization code exchange, callback handling, no raw tokens/errors in UI/logs, invalid scope and redirect behavior.
4. Use short-lived client, confirm refresh token present, note expiry, wait at least 75 seconds, request fresh token, verify expiry advances; test force refresh and repeated requests. Confirm rotated refresh token remains persisted. Try protected API and check HTTP status (2xx expected when granted). Try no offline_access, offline network, invalid_grant and cancelled sign-in.
5. Force close and relaunch after a completed session. Live screen restores configuration and session, then call protected API. Test cold restart after refresh, local sign-out then restart (no saved session), locked device/storage failure, corrupted snapshot, no plaintext credentials or backups. Test activity recreation separately; in-flight browser transactions are not resumed in this alpha.
6. Configure registered post-logout redirect, test provider logout success and cancellation, restart after success. Test revocation with advertised public-client endpoint, unsupported endpoint and partial failure; verify local cleanup, server behavior and SSO cookie distinction.
7. Test actual devices, server-side identity validation, upstream library logs, app links, security audit, publishing and consumption in a separate KMP app before production.
