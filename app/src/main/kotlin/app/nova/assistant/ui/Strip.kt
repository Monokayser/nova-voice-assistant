package app.nova.assistant.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Region
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nova.assistant.Assistant
import app.nova.assistant.AssistantState
import app.nova.assistant.Cue
import app.nova.assistant.Phase
import app.nova.assistant.R
import app.nova.assistant.Turn
import app.nova.assistant.nova
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.delay

private val smoked = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

/** The part of the window that takes touches. Everywhere else, touches belong to the app underneath. */
class TouchArea(private val changed: () -> Unit = {}) {
    private var bounds: Rect? = null

    fun set(next: Rect?) {
        if (bounds == next) return
        bounds = next
        changed()
    }

    fun fill(region: Region) {
        region.setEmpty()
        bounds?.let { r -> region.set(floor(r.left).toInt(), floor(r.top).toInt(), ceil(r.right).toInt(), ceil(r.bottom).toInt()) }
    }
}

/**
 * Nova over another app: a strip of smoked glass along the bottom edge with light in it, and the app above left alone.
 * Words join the light only when there is something to read or choose.
 * [since] is the last exchange before this opened, so an old answer never comes back.
 */
@Composable
fun Strip(state: AssistantState, assistant: Assistant, onClose: () -> Unit, modifier: Modifier = Modifier, since: Long = 0, touch: TouchArea = remember { TouchArea() }) = NovaTheme(LocalLang.current, dark = true) {
    val context = LocalContext.current
    val still = LocalStill.current
    val shown = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(closing) {
        shown.animateTo(if (closing) 0f else 1f, tween(if (still) 0 else if (closing) 180 else 240))
        if (closing) onClose()
    }
    val dismiss = { assistant.silence(); closing = true }

    val turn = state.turns.lastOrNull()?.takeIf { it.id > since }
    // Nothing more to do: leave enough time to read the answer, then go.
    LaunchedEffect(state) {
        if (state.phase != Phase.IDLE || state.permissions.isNotEmpty() || state.unlock) return@LaunchedEffect
        val waiting = turn?.button != null || turn?.choices?.isNotEmpty() == true
        delay(context.readingTime(if (waiting) 30_000 else 4000 + (turn?.nova?.length ?: 0) * 45))
        closing = true
    }
    DisposableEffect(Unit) { onDispose { touch.set(null) } }

    val level by assistant.loudness.collectAsStateWithLifecycle()
    val label = talkLabel(state.phase)
    val doing = phaseLabel(state.phase)
    Column(
        modifier.fillMaxWidth().onGloballyPositioned { touch.set(it.boundsInWindow()) }
            // It comes up out of the edge of the screen and goes back into it.
            .drawWithContent { clipRect(top = size.height * (1 - shown.value)) { this@drawWithContent.drawContent() } }
            // Whatever is underneath, words on it have to stay readable, so this glass is smoked.
            .clip(smoked).background(Brush.verticalGradient(smoke))
            .drawWithContent { drawContent(); drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.36f), Color.Transparent), endY = 40.dp.toPx()), size = Size(size.width, size.height + 60.dp.toPx()), cornerRadius = CornerRadius(24.dp.toPx()), style = Stroke(1.5.dp.toPx())) }
            .pointerInput(Unit) {
                var moved = 0f
                detectVerticalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (moved > 12.dp.toPx()) dismiss() }) { _, by -> moved += by }
            }
            .semantics { dismiss { dismiss(); true } }
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
    ) {
        val said = state.partial.ifEmpty { null }
        val text = said ?: state.hint ?: turn?.nova?.takeIf { it.isNotEmpty() && state.phase != Phase.THINKING }
        AnimatedVisibility(text != null && !closing, enter = fadeIn(tween(160)) + expandVertically(tween(160)), exit = fadeOut(tween(120)) + shrinkVertically(tween(160))) {
            // Keep the words while they go.
            var last by remember { mutableStateOf("") }
            if (text != null) last = text
            Caption(last, said != null, turn.takeIf { said == null && state.hint == null }, state, assistant, dismiss)
        }
        Horizon(
            state.phase, { level },
            Modifier.fillMaxWidth().height(60.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = assistant::toggle)
                .semantics { contentDescription = label; stateDescription = doing },
        )
    }
}

/** Longer for people who asked Android for more time to read or to tap. */
private fun Context.readingTime(usual: Int): Long = if (Build.VERSION.SDK_INT < 29) usual.toLong() else getSystemService(AccessibilityManager::class.java)
    .getRecommendedTimeoutMillis(usual, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS).toLong()

@Composable
private fun Caption(text: String, yours: Boolean, turn: Turn?, state: AssistantState, assistant: Assistant, onClose: () -> Unit) {
    val context = LocalContext.current
    val sounds = context.nova.sounds
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().animateContentSize(tween(140)).padding(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Only a long answer scrolls; on a short one, a swipe down puts the strip away.
        val scroll = rememberScrollState()
        Text(
            text, Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(max = 176.dp)
                .then(if (yours) Modifier else Modifier.verticalScroll(scroll, enabled = scroll.maxValue in 1 until Int.MAX_VALUE)).semantics { liveRegion = LiveRegionMode.Polite },
            style = if (text.length < 110) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = if (yours) colors.onSurfaceVariant else colors.onBackground, maxLines = if (yours) 2 else Int.MAX_VALUE, overflow = if (yours) TextOverflow.StartEllipsis else TextOverflow.Clip,
        )
        val choices = turn?.choices.orEmpty()
        val button = turn?.button
        // A plain answer needs no buttons: it goes by itself, and the strip can be tapped or swiped away.
        if (choices.isNotEmpty()) Choices(choices, Modifier.padding(horizontal = if (choices.all { iconFor(it) != null }) 16.dp else 0.dp)) { assistant.submit(it) }
        else if (state.phase == Phase.IDLE && (button != null || state.hint != null || turn?.failed == true)) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (button != null) MainButton(button.label, Modifier.padding(start = 8.dp)) {
                sounds.play(Cue.TAP)
                try { context.startActivity(Intent(button.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { }
                onClose()
            } else {
                IconButton(R.drawable.ic_mic, tr("Talk to Nova", "Nova-র সাথে কথা বলুন"), cue = null) { assistant.listen() }
                IconButton(R.drawable.ic_keyboard, tr("Type instead", "লিখে জানান")) {
                    context.startActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.TYPE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    onClose()
                }
            }
            IconButton(R.drawable.ic_close, tr("Close", "বন্ধ করুন"), onClick = onClose)
        }
    }
}
