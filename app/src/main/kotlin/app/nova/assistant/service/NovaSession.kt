package app.nova.assistant.service

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.service.voice.VoiceInteractionSession
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.nova.assistant.Phase
import app.nova.assistant.R
import app.nova.assistant.nova
import app.nova.assistant.ui.AssistActivity
import app.nova.assistant.ui.Strip
import app.nova.assistant.ui.NovaTheme
import app.nova.assistant.ui.TouchArea
import app.nova.assistant.ui.canHear

/**
 * The strip of light in the window Android gives the default assistant. The app underneath keeps running, and keeps
 * every touch that does not land on the strip.
 */
class NovaSession(context: Context) : VoiceInteractionSession(context), LifecycleOwner, SavedStateRegistryOwner {
    private val life = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = life
    override val savedStateRegistry get() = saved.savedStateRegistry

    private val assistant get() = context.nova.assistant
    private val touch = TouchArea { content?.requestLayout() }
    private var content: View? = null
    private var shows by mutableIntStateOf(0)
    private var since = 0L

    /** Set when a screen takes over: this window goes, but the conversation carries on. */
    private var handingOver = false

    init {
        setTheme(R.style.Nova_Overlay)
        saved.performRestore(null)
    }

    override fun onCreate() {
        super.onCreate()
        life.currentState = Lifecycle.State.CREATED
        // Android offers assistants a copy of what is on the screen. Nova has no use for it.
        setDisabledShowContext(SHOW_WITH_ASSIST or SHOW_WITH_SCREENSHOT)
    }

    /** The lock screen, a dark screen and the first microphone request need a real screen. */
    private fun needsScreen() = !context.canHear || context.getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
        !context.getSystemService(PowerManager::class.java).isInteractive

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        setUiEnabled(!needsScreen())
    }

    override fun onCreateContentView(): View {
        window.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            WindowCompat.setDecorFitsSystemWindows(w, false)
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
            w.decorView.setViewTreeLifecycleOwner(this)
            w.decorView.setViewTreeSavedStateRegistryOwner(this)
        }
        return ComposeView(context).also { view ->
            content = view
            view.setContent {
                val prefs by context.nova.settings.flow.collectAsStateWithLifecycle()
                val state by assistant.state.collectAsStateWithLifecycle()
                NovaTheme(prefs.lang) {
                    key(shows) {
                        val first = remember { state.leave }
                        LaunchedEffect(state.leave) { if (state.leave != first) hide() }
                        LaunchedEffect(state.permissions, state.unlock) { if (state.permissions.isNotEmpty() || state.unlock) handOver() }
                        Box(Modifier.fillMaxSize()) { Strip(state, assistant, ::hide, Modifier.align(Alignment.BottomCenter), since, touch) }
                    }
                }
            }
        }
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        touch.fill(outInsets.touchableRegion)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        if (needsScreen()) {
            startAssistantActivity(AssistActivity.intent(context))
            hide()
            return
        }
        since = assistant.state.value.turns.lastOrNull()?.id ?: 0
        shows++
        life.currentState = Lifecycle.State.RESUMED
        assistant.begin()
    }

    private fun handOver() {
        handingOver = true
        startAssistantActivity(AssistActivity.intent(context, carryOn = true))
        hide()
    }

    override fun onHide() {
        super.onHide()
        if (life.currentState != Lifecycle.State.RESUMED) return
        life.currentState = Lifecycle.State.CREATED
        if (handingOver) {
            handingOver = false
            return
        }
        // Closed: stop the microphone, but let a spoken reply finish.
        if (assistant.state.value.phase == Phase.LISTENING) assistant.silence()
        assistant.onLeft()
    }

    override fun onDestroy() {
        life.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
