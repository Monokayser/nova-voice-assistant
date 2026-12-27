package app.nova.assistant.ui

import android.app.KeyguardManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.withResumed
import app.nova.assistant.Assistant
import app.nova.assistant.AssistantState

/** Shows Android's own permission and unlock prompts when the assistant needs them. */
@Composable
fun ComponentActivity.SystemPrompts(assistant: Assistant, state: AssistantState) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val granted = results.isNotEmpty() && results.values.all { it }
        assistant.onPermissions(granted, askAgain = results.keys.any(::shouldShowRequestPermissionRationale))
    }
    // Only the screen in front asks: the main screen can still be visible behind the small window.
    LaunchedEffect(state.permissions) {
        if (state.permissions.isNotEmpty()) lifecycle.withResumed { ask.launch(state.permissions.toTypedArray()) }
    }
    LaunchedEffect(state.unlock) {
        if (state.unlock) lifecycle.withResumed { } else return@LaunchedEffect
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(
            this@SystemPrompts,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = assistant.onUnlock(true)
                override fun onDismissCancelled() = assistant.onUnlock(false)
                override fun onDismissError() = assistant.onUnlock(false)
            },
        )
    }
}
