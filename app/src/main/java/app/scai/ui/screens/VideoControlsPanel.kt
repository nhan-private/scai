package app.scai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.scai.domain.PhotoControl
import app.scai.domain.RecPhase
import app.scai.domain.RecordingState
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassCard
import app.scai.ui.components.Timecode
import app.scai.ui.components.ToggleRow
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.rememberTicker
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone

/** Video tab: recording controls, movie modes, video exposure/focus and recording settings. */
@Composable
fun VideoControlsPanel(vm: AppViewModel, focusExtras: @Composable () -> Unit) {
    val controls by vm.videoControls.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val feedback by vm.controlFeedback.collectAsState()
    val rec by vm.recording.collectAsState()
    val settings by vm.settings.collectAsState()
    VideoControlsContent(controls, pending, feedback, rec,
        PhotoControlActions(step = vm::stepControl, select = vm::selectControl, auto = vm::setControlAuto),
        onRecord = { vm.toggleRecording() },
        peaking = settings.monitor.peaking,
        onPeaking = { on -> vm.graph.settings.updateMonitor { it.withTool(4, on) } },
        focusExtras = focusExtras)
}

/** Stateless video panel (rendered in tests). */
@Composable
fun VideoControlsContent(
    controls: List<PhotoControl>, pending: Set<String>, feedback: Map<String, String>, rec: RecordingState,
    actions: PhotoControlActions, onRecord: () -> Unit, peaking: Boolean, onPeaking: (Boolean) -> Unit,
    focusExtras: @Composable () -> Unit = {},
) {
    RecordingCard(rec, onRecord)
    PhotoControlsContent(controls, pending, feedback, actions) {
        GlassCard {
            ToggleRow(t("Focus Peaking"), peaking, onPeaking, t("Outlines what is in focus on Live View. The camera does not let SCAI set how fast focus moves between two points."), Glyph.Peaking, Tone.Teal)
        }
        focusExtras()
    }
}

@Composable
private fun RecordingCard(rec: RecordingState, onRecord: () -> Unit) {
    val now = rememberTicker(rec.recording)
    val available = rec.phase != RecPhase.UNAVAILABLE
    val busy = rec.phase == RecPhase.STARTING || rec.phase == RecPhase.STOPPING
    GlassCard(padding = PaddingValues(16.dp), gap = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ShutterButton(video = true, recording = rec.recording, busy = busy, enabled = available && !busy, onTap = onRecord, onHold = {}, buttonSize = 64.dp)
            Column(Modifier.weight(1f)) {
                Text(phaseTitle(rec), style = ScaiType.title, color = if (rec.recording) ScaiColors.Bad else ScaiColors.TextPrimary)
                val start = rec.startedAtMillis
                if (rec.recording && start != null) Text(Timecode.format(now - start), style = ScaiType.value, color = ScaiColors.TextPrimary)
                confirmationText(rec)?.let { Text(t(it), style = ScaiType.caption, color = if (rec.confirmed) ScaiColors.Good else ScaiColors.TextSecondary) }
            }
        }
        rec.issue?.let { UnavailableNote(t(it), icon = Glyph.Warning) }
        if (!available) UnavailableNote(t("This connection has no record control. Start recording on the camera."))
    }
}

@Composable
private fun phaseTitle(rec: RecordingState): String = t(when (rec.phase) {
    RecPhase.UNAVAILABLE -> "Recording not available"
    RecPhase.IDLE -> "Ready to record"
    RecPhase.STARTING -> "Starting…"
    RecPhase.STOPPING -> "Stopping…"
    RecPhase.RECORDING -> "Recording"
    RecPhase.UNCONFIRMED -> if (rec.recording) "Recording, not confirmed" else "Stopped, not confirmed"
    RecPhase.CONNECTION_LOST -> "Connection lost"
})

private fun confirmationText(rec: RecordingState): String? = when {
    rec.phase == RecPhase.UNAVAILABLE -> null
    rec.confirmed -> "Confirmed by the camera"
    !rec.stateReported -> "This camera does not report whether it is recording. Check the REC mark on its screen."
    else -> "Waiting for the camera to confirm"
}
