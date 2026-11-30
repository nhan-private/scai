package app.scai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.scai.domain.PhotoControl
import app.scai.domain.RecPhase
import app.scai.domain.RecordingState
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassChip
import app.scai.ui.components.UnavailableNote
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.delay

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
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 4.dp) {
            Column(Modifier.padding(14.dp)) {
                Text(t("Focus assistance").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(t("Focus Peaking"), peaking, { onPeaking(!peaking) })
                }
                Text(t("Peaking and digital magnification are shown on the live view in Monitor. Focus transition (speed between points) is not exposed by the camera's remote protocol."),
                    style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
            }
        }
        focusExtras()
    }
}

@Composable
private fun RecordingCard(rec: RecordingState, onRecord: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(rec.recording) { while (rec.recording) { now = System.currentTimeMillis(); delay(250) } }
    val available = rec.phase != RecPhase.UNAVAILABLE
    val busy = rec.phase == RecPhase.STARTING || rec.phase == RecPhase.STOPPING
    GlassSurface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(26.dp), tone = GlassTone.Regular) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))
                        .semantics { role = Role.Button; contentDescription = if (rec.recording) "Stop recording" else "Start recording" }
                        .clickable(enabled = available && !busy) { onRecord() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp, color = ScaiColors.Rec)
                    else Box(Modifier.size(if (rec.recording) 26.dp else 40.dp).clip(if (rec.recording) RoundedCornerShape(6.dp) else CircleShape)
                        .background(if (available) ScaiColors.Rec else ScaiColors.TextTertiary))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(phaseTitle(rec), style = ScaiType.title, color = if (rec.recording) ScaiColors.Rec else ScaiColors.TextPrimary)
                    val start = rec.startedAtMillis
                    if (rec.recording && start != null) {
                        val secs = ((now - start) / 1000).coerceAtLeast(0)
                        Text("%02d:%02d:%02d".format(secs / 3600, (secs / 60) % 60, secs % 60), style = ScaiType.mono, color = ScaiColors.TextPrimary)
                    }
                    Text(t(confirmationText(rec)), style = ScaiType.caption, color = if (rec.confirmed) ScaiColors.Good else ScaiColors.TextSecondary)
                }
            }
            rec.issue?.let { Spacer(Modifier.height(8.dp)); UnavailableNote(t(it)) }
            if (!available) { Spacer(Modifier.height(8.dp)); UnavailableNote(t("Movie recording is not available on this connection (the camera does not report a movie record control).")) }
        }
    }
}

@Composable
private fun phaseTitle(rec: RecordingState): String = t(when (rec.phase) {
    RecPhase.UNAVAILABLE -> "Recording unavailable"
    RecPhase.IDLE -> "Standby"
    RecPhase.STARTING -> "Starting…"
    RecPhase.STOPPING -> "Stopping…"
    RecPhase.RECORDING -> "● REC"
    RecPhase.UNCONFIRMED -> if (rec.recording) "REC (not confirmed)" else "Standby (not confirmed)"
    RecPhase.CONNECTION_LOST -> "Connection lost"
})

private fun confirmationText(rec: RecordingState): String = when {
    rec.phase == RecPhase.UNAVAILABLE -> ""
    rec.confirmed -> "Confirmed by the camera"
    !rec.stateReported -> "This camera does not report its recording state here; check the camera's REC indicator"
    else -> "Waiting for the camera to confirm"
}
