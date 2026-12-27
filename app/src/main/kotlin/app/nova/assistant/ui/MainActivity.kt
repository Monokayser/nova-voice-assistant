package app.nova.assistant.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.nova.assistant.Phase
import app.nova.assistant.nova
import app.nova.assistant.service.WakeService
import kotlinx.coroutines.launch

enum class Page { HOME, COMMANDS, SETTINGS, SAVED, ROUTINES }

class MainActivity : ComponentActivity() {
    /** Goes up on every return to the app, so permission rows show their current state. */
    private var visits by mutableIntStateOf(0)

    /** Goes up each time someone chose to type instead of talk, from the light over another app. */
    private var typing by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.getBooleanExtra(TYPE, false)) typing++
        // Unpack the offline model early, so the first command does not wait for it.
        lifecycleScope.launch { runCatching { nova.model.get() } }
        setContent {
            val prefs by nova.settings.flow.collectAsStateWithLifecycle()
            NovaTheme(prefs.lang) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Pages(prefs.welcomed) }
            }
        }
    }

    @Composable
    private fun Pages(welcomed: Boolean) {
        val assistant = nova.assistant
        val state by assistant.state.collectAsStateWithLifecycle()
        var page by rememberSaveable { mutableStateOf(Page.HOME) }
        SystemPrompts(assistant, state)
        val first = remember { state.leave }
        LaunchedEffect(state.leave) {
            if (state.leave != first && assistant.wantsScreenBehind && lifecycle.currentState == Lifecycle.State.RESUMED) moveTaskToBack(true)
        }
        BackHandler(page != Page.HOME) { page = if (page == Page.SAVED || page == Page.ROUTINES) Page.SETTINGS else Page.HOME }
        if (!welcomed) {
            Welcome()
            return
        }
        LaunchedEffect(typing) { if (typing > 0) page = Page.HOME }
        Crossfade(page, animationSpec = tween(if (LocalStill.current) 0 else 150), label = "page") { at -> when (at) {
            Page.HOME -> Home(state, assistant, typing, onCommands = { page = Page.COMMANDS }, onSettings = { page = Page.SETTINGS })
            Page.COMMANDS -> Commands(onBack = { page = Page.HOME }) { page = Page.HOME; assistant.submit(it) }
            Page.SETTINGS -> SettingsPage(visits, onBack = { page = Page.HOME }, onSaved = { page = Page.SAVED }, onRoutines = { page = Page.ROUTINES })
            Page.SAVED -> Saved(onBack = { page = Page.SETTINGS })
            Page.ROUTINES -> Routines(onBack = { page = Page.SETTINGS })
        } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(TYPE, false)) typing++
    }

    override fun onResume() {
        super.onResume()
        visits++
        // Android lets an app open the microphone service only while it is on screen, so catch up here.
        if (!WakeService.running) WakeService.start(this)
    }

    override fun onStop() {
        super.onStop()
        val assistant = nova.assistant
        if (!isChangingConfigurations && assistant.state.value.phase == Phase.LISTENING) assistant.silence()
        assistant.onLeft()
    }

    companion object {
        const val TYPE = "type"
    }
}

fun android.content.Context.allowed(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

val android.content.Context.canHear get() = allowed(Manifest.permission.RECORD_AUDIO)
