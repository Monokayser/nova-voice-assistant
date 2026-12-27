package app.nova.assistant.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nova.assistant.Cue
import app.nova.assistant.Phase
import app.nova.assistant.R
import app.nova.assistant.nova
import kotlin.math.abs
import kotlin.math.roundToInt

/** How strong an icon is that waits to be chosen. */
internal const val QUIET = 0.7f

/** Adds Nova's sound to a tap. */
@Composable
fun sounding(cue: Cue? = Cue.TAP, then: () -> Unit): () -> Unit {
    val sounds = LocalContext.current.nova.sounds
    return { if (cue != null) sounds.play(cue); then() }
}

@Composable
fun onOff(on: Boolean) = if (on) tr("On", "চালু") else tr("Off", "বন্ধ")

/** A button that is only an icon. [label] is what a screen reader says. With [solid] it is the main one; [glass] is for one that stands by itself. */
@Composable
fun IconButton(
    @DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, size: Dp = 56.dp, ink: Color = MaterialTheme.colorScheme.onBackground,
    page: Color = MaterialTheme.colorScheme.background, solid: Boolean = false, glass: Boolean = false, enabled: Boolean = true, cue: Cue? = Cue.TAP, onClick: () -> Unit,
) = Box(
    modifier.size(size).clip(CircleShape).then(if (solid) Modifier.background(ink.copy(alpha = if (enabled) 1f else 0.25f)) else if (glass) Modifier.glass(CircleShape) else Modifier)
        .clickable(enabled = enabled, role = Role.Button, onClick = sounding(cue, onClick)).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Icon(painterResource(icon), null, Modifier.size(24.dp), tint = if (solid) page else ink.copy(alpha = if (enabled) 1f else 0.4f)) }

/** The talk button. It is red only while the microphone really hears you. */
@Composable
fun TalkButton(phase: Phase, live: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.93f else 1f, label = "press")
    val label = talkLabel(phase)
    val doing = phaseLabel(phase)
    Box(
        modifier.size(88.dp).scale(press).clip(CircleShape).background(if (live) Live else colors.onBackground)
            .clickable(source, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label; stateDescription = doing },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(32.dp), tint = if (live) Color.White else colors.background) }
}

/**
 * A row of icons. Tap one, or slide a finger along the row: the display shows each in turn, and lifting the finger chooses.
 * Moving well away from the row first changes nothing.
 */
@Composable
fun IconRow(icons: List<Int>, labels: List<String>, chosen: Int?, modifier: Modifier = Modifier, state: (Int) -> String? = { null }, onHold: (Int?) -> Unit = {}, onPick: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val touch = LocalHapticFeedback.current
    val sounds = LocalContext.current.nova.sounds
    var held by remember { mutableStateOf<Int?>(null) }
    val hold by rememberUpdatedState { i: Int? ->
        if (i != held) {
            if (i != null && held != null) touch.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            held = i
            onHold(i)
        }
    }
    val pick by rememberUpdatedState { i: Int -> sounds.play(Cue.TAP); onPick(i) }
    Row(
        modifier.fillMaxWidth().height(56.dp).pointerInput(icons.size) {
            val away = 72.dp.toPx()
            awaitEachGesture {
                fun under(at: Offset) = if (at.y < -away || at.y > size.height + away) null else (at.x / size.width * icons.size).toInt().coerceIn(0, icons.lastIndex)
                hold(under(awaitFirstDown().position))
                while (true) {
                    val change = awaitPointerEvent().changes.first()
                    if (change.isConsumed) break
                    if (!change.pressed) {
                        under(change.position)?.let { pick(it) }
                        break
                    }
                    change.consume()
                    hold(under(change.position))
                }
                hold(null)
            }
        },
    ) {
        icons.forEachIndexed { i, icon ->
            val lit = i == (held ?: chosen)
            val strength by animateFloatAsState(if (lit) 1f else QUIET, label = "lit")
            val now = state(i)
            Box(
                Modifier.weight(1f).height(56.dp).semantics {
                    contentDescription = labels[i]
                    role = Role.Button
                    selected = i == chosen
                    if (now != null) stateDescription = now
                    onClick { pick(i); true }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(icon), null, Modifier.size(24.dp), tint = ink.copy(alpha = strength)) }
        }
    }
}

/** Common answers have an icon everyone knows; names and anything else stay as words. */
@DrawableRes
fun iconFor(choice: String): Int? = when (choice) {
    "Yes", "হ্যাঁ" -> R.drawable.ic_check
    "No", "না", "Cancel", "বাতিল" -> R.drawable.ic_close
    "Send", "পাঠাও" -> R.drawable.ic_send
    "Change", "বদলাও" -> R.drawable.ic_edit
    else -> null
}

/** The answers to a question: icons side by side, or names one under another. */
@Composable
fun Choices(choices: List<String>, modifier: Modifier = Modifier, ink: Color = MaterialTheme.colorScheme.onBackground, page: Color = MaterialTheme.colorScheme.background, onChoice: (String) -> Unit) {
    if (choices.all { iconFor(it) != null }) Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        choices.forEachIndexed { i, choice -> IconButton(iconFor(choice)!!, choice, size = 56.dp, ink = ink, page = page, solid = i == 0) { onChoice(choice) } }
    } else Column(modifier.fillMaxWidth()) {
        for (choice in choices) Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = sounding { onChoice(choice) }).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(choice, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = ink)
            Icon(painterResource(iconFor(choice) ?: R.drawable.ic_chevron), null, Modifier.size(24.dp), tint = ink.copy(alpha = 0.6f))
        }
    }
}

/** The one button on a screen that needs words. */
@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, ink: Color = MaterialTheme.colorScheme.onBackground, page: Color = MaterialTheme.colorScheme.background, onClick: () -> Unit) = Box(
    modifier.clip(CircleShape).background(ink).clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
) { Text(label, style = MaterialTheme.typography.labelLarge, color = page) }

/** A line in a list: an icon, a few words, and a control at the end. */
@Composable
fun Line(@DrawableRes icon: Int?, title: String, detail: String? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = sounding(then = onClick)) else Modifier).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    LineText(icon, title, detail, Modifier.weight(1f))
    end()
}

@Composable
fun Toggle(@DrawableRes icon: Int, title: String, detail: String? = null, on: Boolean, change: (Boolean) -> Unit) {
    val sounds = LocalContext.current.nova.sounds
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { sounds.play(Cue.TAP); change(it) }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LineText(icon, title, detail, Modifier.weight(1f))
        Lever(on)
    }
}

/** Full, with the knob at the end, when on. An empty outline when off. */
@Composable
private fun Lever(on: Boolean) {
    val ink = MaterialTheme.colorScheme.onBackground
    val rest = MaterialTheme.colorScheme.outline
    val page = MaterialTheme.colorScheme.background
    val at by animateFloatAsState(if (on) 1f else 0f, label = "lever")
    Canvas(Modifier.size(50.dp, 30.dp)) {
        val line = 1.6.dp.toPx()
        val round = CornerRadius(size.height / 2)
        drawRoundRect(ink.copy(alpha = at), cornerRadius = round)
        drawRoundRect(rest.copy(alpha = 1 - at), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, Stroke(line))
        val r = 8.dp.toPx() + 3.dp.toPx() * at
        drawCircle(lerp(rest, page, at), r, Offset(size.height / 2 + (size.width - size.height) * at, center.y))
    }
}

@Composable
private fun LineText(@DrawableRes icon: Int?, title: String, detail: String?, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onBackground)
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A few steps from less to more. Tap a step or slide along them. */
@Composable
fun Steps(@DrawableRes icon: Int, name: String, count: Int, value: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val rest = MaterialTheme.colorScheme.outline
    val touch = LocalHapticFeedback.current
    var at by remember(value) { mutableIntStateOf(value) }
    val change by rememberUpdatedState(onChange)
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = ink)
        Canvas(
            Modifier.weight(1f).height(48.dp)
                .semantics {
                    contentDescription = name
                    progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..(count - 1f), count - 2)
                    setProgress { to -> to.roundToInt().coerceIn(0, count - 1).let { if (it != at) { at = it; change(it) } }; true }
                }
                .pointerInput(count) {
                    awaitEachGesture {
                        fun aim(x: Float) {
                            val step = (x / size.width * count).toInt().coerceIn(0, count - 1)
                            if (step != at) { at = step; touch.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                        val before = at
                        val start = awaitFirstDown().position
                        aim(start.x)
                        while (true) {
                            val finger = awaitPointerEvent().changes.first()
                            if (!finger.pressed) break
                            val moved = finger.position - start
                            // Up or down is scrolling the page, and leaves the setting as it was.
                            if (abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) > abs(moved.x)) {
                                at = before
                                return@awaitEachGesture
                            }
                            if (finger.position.x != finger.previousPosition.x) finger.consume()
                            aim(finger.position.x)
                        }
                        change(at)
                    }
                },
        ) {
            val wide = size.width / count
            for (i in 0 until count) drawCircle(if (i <= at) ink else rest.copy(alpha = 0.55f), if (i == at) 9.dp.toPx() else 3.2.dp.toPx(), Offset(wide * (i + 0.5f), center.y))
        }
    }
}

/** An explanation that stays out of the way until someone asks for it. */
@Composable
fun Heading(title: String, help: String? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (help != null) IconButton(R.drawable.ic_info, if (open) tr("Hide help", "ব্যাখ্যা লুকান") else tr("Help", "ব্যাখ্যা"), size = 48.dp, cue = Cue.POP) { open = !open }
        }
        if (help != null) AnimatedVisibility(open) {
            Text(help, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A line to write on. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String?, modifier: Modifier = Modifier, example: String = "", lines: Int = 1, problem: String? = null,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium, hidden: VisualTransformation = VisualTransformation.None,
    keys: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
                .drawBehind { drawLine(if (problem == null) colors.outline else colors.error, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx()) }.padding(vertical = 12.dp),
            textStyle = style.copy(color = colors.onBackground), singleLine = lines == 1, minLines = lines, cursorBrush = SolidColor(Live),
            visualTransformation = hidden, keyboardOptions = keys, keyboardActions = actions,
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(example, style = style, color = colors.onSurfaceVariant); inner() } },
        )
        if (problem != null) Text(problem, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = colors.error)
    }
}

/** A page whose lines pass under a bar of frosted glass. */
@Composable
fun PageFrame(title: String, onBack: () -> Unit, top: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val behind = rememberGraphicsLayer()
    val edges = WindowInsets.safeDrawing.asPaddingValues()
    val sides = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    val bar = edges.calculateTopPadding() + 64.dp
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().seenThrough(behind).backdrop().then(sides).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                if (top != null) Column(Modifier.padding(top = bar)) { top() }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = if (top == null) bar + 8.dp else 8.dp, bottom = edges.calculateBottomPadding() + 32.dp), content = content)
            }
        }
        Box(Modifier.fillMaxWidth().height(bar).frosted(behind).then(sides), contentAlignment = Alignment.BottomCenter) {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(R.drawable.ic_back, tr("Back", "ফিরে যান"), onClick = onBack)
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
