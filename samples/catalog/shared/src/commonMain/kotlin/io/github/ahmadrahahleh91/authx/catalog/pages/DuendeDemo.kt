package io.github.ahmadrahahleh91.authx.catalog.pages

import io.github.ahmadrahahleh91.authx.AuthConfig

/** Published Duende public-client scopes. Do not silently drop unrecognized scopes. */
internal object DuendeDemo {
    public const val ISSUER: String = "https://demo.duendesoftware.com"
    public const val CLIENT: String = "interactive.public"
    public const val SHORT_CLIENT: String = "interactive.public.short"
    public const val API: String = "https://demo.duendesoftware.com/api/test"
    public val allowedScopes: Set<String> = setOf("openid", "profile", "email", "api", "offline_access")
    public fun config(redirectUri: String, shortLived: Boolean = false): AuthConfig =
        AuthConfig(ISSUER, if (shortLived) SHORT_CLIENT else CLIENT, redirectUri, allowedScopes)
    public fun invalidScopes(config: AuthConfig): Set<String> =
        if (config.issuer == ISSUER && config.clientId in setOf(CLIENT, SHORT_CLIENT)) config.scopes - allowedScopes else emptySet()
}
