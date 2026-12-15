package io.github.ahmadrahahleh91.authx

/** Entry point for a shared authentication client. Inject one platform engine per client. */
public object AuthX {
    public fun create(config: AuthConfig, engine: AuthEngine): AuthClient = AuthClient(config, engine)
}
