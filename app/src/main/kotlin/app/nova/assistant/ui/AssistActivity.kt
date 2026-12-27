package app.nova.assistant.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nova.assistant.Phase
import app.nova.assistant.nova

/**
 * The strip of light as an ordinary screen: for phones where Nova is not the default assistant, for the lock screen,
 * and for Android's permission and unlock prompts, which need one. Touching anything else closes it.
 */
class AssistActivity : ComponentActivity() {
    private var since = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        // No tint behind the navigation buttons: the light is drawn there.
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val assistant = nova.assistant
        since = savedInstanceState?.getLong(SINCE) ?: assistant.state.value.turns.lastOrNull()?.id ?: 0
        // When carrying on, the assistant is in the middle of something and only needs a screen to ask from.
        if (savedInstanceState == null && !intent.getBooleanExtra(CARRY_ON, false)) {
            // A question left over from last time must not be answered by whatever is said now.
            assistant.silence()
            assistant.listen()
        }
        setContent {
            val prefs by nova.settings.flow.collectAsStateWithLifecycle()
            val state by assistant.state.collectAsStateWithLifecycle()
            val first = remember { state.leave }
            LaunchedEffect(state.leave) { if (state.leave != first) finish() }
            NovaTheme(prefs.lang) {
                SystemPrompts(assistant, state)
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { assistant.silence(); finish() }.clearAndSetSemantics { },
                    )
                    Strip(state, assistant, ::finish, Modifier.align(Alignment.BottomCenter), since)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(SINCE, since)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!intent.getBooleanExtra(CARRY_ON, false)) nova.assistant.listen()
    }

    override fun onStop() {
        super.onStop()
        val assistant = nova.assistant
        // Left some other way: stop the microphone, but let a spoken reply finish.
        if (!isChangingConfigurations && assistant.state.value.phase == Phase.LISTENING) assistant.silence()
        assistant.onLeft()
    }

    companion object {
        private const val SINCE = "since"
        private const val CARRY_ON = "carryOn"

        fun intent(context: Context, carryOn: Boolean = false): Intent = Intent(context, AssistActivity::class.java).putExtra(CARRY_ON, carryOn)
    }
}
