package fr.familly.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import fr.familly.app.data.SessionRepository
import fr.familly.app.domain.RecipeImporter
import fr.familly.app.notify.Notifier
import fr.familly.app.ui.AppRoot
import fr.familly.app.ui.PendingNav
import fr.familly.app.ui.importRoute
import fr.familly.app.ui.theme.FamillyTheme

class MainActivity : ComponentActivity() {

    private val sessionRepo by lazy { SessionRepository(applicationContext) }
    private var pending by mutableStateOf<PendingNav?>(null)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.canNotify(this)) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            FamillyTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot(sessionRepo, pending) { pending = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Ouverture depuis une notification, ou recette partagée depuis le navigateur. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(Notifier.EXTRA_ROUTE)?.let { pending = PendingNav(it); return }
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            RecipeImporter.extractUrl(text)?.let { pending = PendingNav(importRoute(it)) }
        }
    }
}
