package io.github.ahmadrahahleh91.authx.catalog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.ahmadrahahleh91.authx.appauth.AndroidAppAuthEngine

class MainActivity : ComponentActivity() {
    private var embeddedDemoRunner: AndroidEmbeddedDemoRunner? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val engine = AndroidAppAuthEngine(this)
        val demoRunner = AndroidEmbeddedDemoRunner(this)
        embeddedDemoRunner = demoRunner
        setContent { AuthXCatalogApp(engine, demoRunner) }
    }

    override fun onDestroy() {
        embeddedDemoRunner?.cancel()
        embeddedDemoRunner = null
        super.onDestroy()
    }
}
