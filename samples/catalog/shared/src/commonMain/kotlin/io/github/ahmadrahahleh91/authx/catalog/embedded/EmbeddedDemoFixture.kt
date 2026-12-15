package io.github.ahmadrahahleh91.authx.catalog.embedded

/** Catalog-only contract. Never use this host for production credentials. */
public interface EmbeddedDemoCallback { public fun complete(result: String) }
public interface EmbeddedDemoRunner {
    public fun start(username: String, password: String, callback: EmbeddedDemoCallback)
    public fun cancel()
}

/** Fixed public demo account and endpoints; no arbitrary issuer or credential injection. */
public object EmbeddedDemoFixture {
    public const val username: String = "alice"
    public const val password: String = "alice"
    public const val origin: String = "https://demo.duendesoftware.com"
    public const val clientId: String = "interactive.public"
    public const val scopes: String = "openid profile api"
    public const val redirectUri: String = "http://127.0.0.1:7890/"
    public const val tokenEndpoint: String = "$origin/connect/token"
    public const val apiEndpoint: String = "$origin/api/test"
    public fun accepts(username: String, password: String): Boolean =
        username == this.username && password == this.password

    /** Only the published test account; fail closed if the provider changes its login form. */
    public val script: String = """
        (function() {
          if (location.origin !== 'https://demo.duendesoftware.com' ||
              !/^\/account\/login(?:\/index)?\/?$/i.test(location.pathname)) return 'unexpected_page';
          const u = document.querySelector('input[name="Input.Username"]');
          const p = document.querySelector('input[name="Input.Password"]');
          const form = u && u.form;
          if (!form || !p || p.form !== form || p.type !== 'password' || form.method.toLowerCase() !== 'post') return 'unexpected_page';
          const action = new URL(form.action, location.href);
          if (action.origin !== location.origin || !/^\/account\/login(?:\/index)?\/?$/i.test(action.pathname)) return 'unexpected_page';
          const submit = form.querySelector('button[name="Input.Button"][value="login"],input[name="Input.Button"][value="login"]');
          if (!submit || !form.querySelector('input[name="__RequestVerificationToken"]')) return 'unexpected_page';
          u.value = 'alice'; p.value = 'alice'; submit.click();
          return 'submitted';
        })()
    """.trimIndent()
}
