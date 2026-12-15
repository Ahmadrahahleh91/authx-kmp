import io.github.ahmadrahahleh91.authx.catalog.embedded.EmbeddedDemoFixture

fun main() {
    val f = EmbeddedDemoFixture
    check(f.accepts("alice", "alice"))
    check(!f.accepts("alice", "wrong"))
    check(!f.accepts("other", "alice"))
    check(f.scopes == "openid profile api")
    check(f.tokenEndpoint == "https://demo.duendesoftware.com/connect/token")
    println("const assert = require('node:assert/strict');")
    println("const attempt = () => ${f.script};")
    println("""
        const trusted = 'https://demo.duendesoftware.com';
        let clicks = 0;
        const form = { action: trusted+'/Account/Login', method: 'POST', querySelector: s => s.includes('Input.Button') ? {click:()=>clicks++} : {} };
        const user = {form, value:''}; const pass = {form, type:'password', value:''};
        globalThis.location = new URL(trusted+'/Account/Login');
        globalThis.document = {querySelector: s=>s.includes('Username')?user:pass};
        assert.equal(attempt(), 'submitted'); assert.equal(clicks, 1);
        assert.equal(user.value,'alice'); assert.equal(pass.value,'alice');
        form.action='https://example.invalid/login';
        assert.equal(attempt(), 'unexpected_page'); assert.equal(clicks, 1);
        form.action=trusted+'/Account/Login';
        globalThis.location = new URL('https://example.invalid/Account/Login');
        assert.equal(attempt(), 'unexpected_page'); assert.equal(clicks, 1);
        globalThis.location = new URL(trusted+'/Consent');
        assert.equal(attempt(), 'unexpected_page'); assert.equal(clicks, 1);
        console.log('PASS: demo credential restriction, known configuration, allowed form and rejection of unexpected origins/actions/pages');
    """.trimIndent())
}
