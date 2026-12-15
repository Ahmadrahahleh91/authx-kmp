package io.github.ahmadrahahleh91.authx

/** Native public clients only: HTTPS issuer, authorization code and PKCE. */
public data class AuthConfig(
    public val issuer: String,
    public val clientId: String,
    public val redirectUri: String,
    public val scopes: Set<String> = setOf("openid", "profile", "email"),
) {
    init {
        require(issuer.startsWith("https://") && issuer.length > 8 && issuer.none { it.isWhitespace() } && '?' !in issuer && '#' !in issuer && '@' !in issuer.substringAfter("https://").substringBefore('/')) { "An HTTPS issuer without query, fragment or credentials is required." }
        require(clientId.isNotBlank() && clientId.none { it.isWhitespace() }) { "A public client ID is required." }
        require(redirectUri.matches(Regex("[a-z][a-z0-9+.-]*:/[^?#\\s]+")) && !redirectUri.startsWith("http:") && !redirectUri.startsWith("https:")) { "Register a private-use redirect URI for this alpha." }
        require(scopes.isNotEmpty() && scopes.all { it.isNotBlank() && it.all { ch -> ch.code == 0x21 || ch.code in 0x23..0x5B || ch.code in 0x5D..0x7E } }) { "Invalid scopes." }
    }
}

/** Non-secret, deterministic session binding; never use as an authorization proof. */
public fun AuthConfig.sessionDescriptor(): String = listOf(issuer, clientId, redirectUri, scopes.sorted().joinToString(" ")).joinToString("\n")

public fun authConfigFromSessionDescriptor(descriptor: String): AuthConfig {
    val parts = descriptor.split('\n')
    require(parts.size == 4)
    return AuthConfig(parts[0], parts[1], parts[2], parts[3].split(' ').toSet())
}
