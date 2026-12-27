package app.nova.assistant.ui

import android.content.ActivityNotFoundException
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.nova.assistant.R
import app.nova.assistant.Turn

/** The larger the words, the fewer of them. */
@Composable
fun sayStyle(length: Int) = when {
    length < 64 -> MaterialTheme.typography.displaySmall
    length < 150 -> MaterialTheme.typography.headlineSmall
    else -> MaterialTheme.typography.bodyLarge
}

@Composable
fun Say(text: String, modifier: Modifier = Modifier, faint: Boolean = false) = Text(
    text, modifier.fillMaxWidth().padding(horizontal = 16.dp), style = sayStyle(text.length), textAlign = if (text.length < 150) TextAlign.Center else TextAlign.Start,
    color = if (faint) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
)

/** One exchange: what you said small, the answer large. */
@Composable
fun TurnView(turn: Turn, latest: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (turn.you.isNotEmpty()) Text(
            turn.you, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (!turn.nova.isNullOrEmpty()) SelectionContainer { Say(turn.nova, if (latest) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier) }
        turn.button?.let { button ->
            MainButton(button.label, Modifier.padding(top = 12.dp), onClick = sounding { try { context.startActivity(button.intent) } catch (_: ActivityNotFoundException) { } })
        }
    }
}

/** Which of the last answers this is. Swipe the words sideways for the others. */
@Composable
fun PageMarks(count: Int, at: Int) {
    val ink = MaterialTheme.colorScheme.onBackground
    val shown = count.coerceAtMost(9)
    val first = (at - shown / 2).coerceIn(0, count - shown)
    val label = tr("Answer ${at + 1} of $count", "$count-এর মধ্যে ${at + 1} নম্বর উত্তর")
    Canvas(Modifier.padding(vertical = 8.dp).size((shown * 11).dp, 8.dp).semantics { contentDescription = label }) {
        val step = size.width / shown
        for (i in 0 until shown) drawCircle(ink.copy(alpha = if (first + i == at) 1f else 0.32f), if (first + i == at) 2.6.dp.toPx() else 2.dp.toPx(), Offset(step * (i + 0.5f), center.y))
    }
}

/** Typing instead of talking, for quiet places. */
@Composable
fun TypeBar(onTalk: () -> Unit, onSend: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() {
        if (text.isNotBlank()) onSend(text)
        text = ""
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).glass().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconButton(R.drawable.ic_mic, tr("Talk instead", "মুখে বলুন"), onClick = onTalk)
        Field(
            text, { text = it }, null, Modifier.weight(1f).focusRequester(focus), example = tr("Type here", "এখানে লিখুন"), style = MaterialTheme.typography.titleLarge,
            keys = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { send() }),
        )
        IconButton(R.drawable.ic_send, tr("Send", "পাঠান"), solid = true, enabled = text.isNotBlank(), onClick = ::send)
    }
}
