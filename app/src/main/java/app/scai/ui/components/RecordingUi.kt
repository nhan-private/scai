package app.scai.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.scai.domain.RecPhase
import app.scai.domain.RecordingState
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.delay
import java.util.Locale

object Timecode {
    /** Elapsed time as HH:MM:SS (never negative). */
    fun format(elapsedMs: Long): String {
        val s = (elapsedMs / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
    }
}

/** Wall clock that ticks every 250 ms while [active] (for running timecodes). */
@Composable
fun rememberTicker(active: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) { while (active) { now = System.currentTimeMillis(); delay(250) } }
    return now
}

/**
 * Recording tally and running time, from the one authoritative recording state ([RecordingState] from
 * VideoController): it keeps the original start across a reconnection and stays visible (in
 * amber) while the link is lost or the camera has not confirmed. Shown only while recording.
 */
@Composable
fun RecTally(rec: RecordingState, modifier: Modifier = Modifier) {
    if (!rec.recording) return
    val now = rememberTicker(true)
    val uncertain = rec.phase == RecPhase.UNCONFIRMED || rec.phase == RecPhase.CONNECTION_LOST
    val color = if (uncertain) ScaiColors.Warn else ScaiColors.Rec
    // The tally breathes only while the camera is really recording, like the lamp on the camera.
    val pulse = remember { Animatable(1f) }
    val reduce = LocalScaiUi.current.reduceMotion
    LaunchedEffect(reduce) { if (reduce) pulse.snapTo(1f) else while (true) { pulse.animateTo(0.35f, tween(700)); pulse.animateTo(1f, tween(700)) } }
    val time = rec.startedAtMillis?.let { Timecode.format(now - it) } ?: "--:--:--"
    val suffix = when (rec.phase) { RecPhase.CONNECTION_LOST -> " · " + t("link lost"); RecPhase.UNCONFIRMED -> " · " + t("not confirmed"); else -> "" }
    val spoken = t("Recording") + " $time$suffix"
    Row(modifier.semantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse.value }.background(color, CircleShape))
        Text("REC $time$suffix", style = ScaiType.mono, color = if (uncertain) color else ScaiColors.TextPrimary, maxLines = 1)
    }
}
