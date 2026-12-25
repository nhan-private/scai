package app.scai.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.core.camera.TransferOrigin
import app.scai.core.transfer.TransferRecord
import app.scai.core.transfer.TransferState
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.components.EmptyState
import app.scai.ui.components.FocusClearOfBars
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.PAGE_MARGIN
import app.scai.ui.components.PAGE_WIDTH
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.StatusPill
import app.scai.ui.fileSize
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone

/** Every file on its way to this phone, and what became of the earlier ones. */
@Composable
internal fun TransferCenter(vm: AppViewModel, bottom: Dp) {
    val items by vm.transfers.collectAsState()
    val sum by vm.transferSummary.collectAsState()
    val finished = setOf(TransferState.SAVED, TransferState.DUPLICATE, TransferState.SKIPPED, TransferState.CANCELLED)
    val done = items.filter { it.state in finished }
    FocusClearOfBars(0.dp, bottom) {
        LazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, top = 2.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "status") {
                Column(Modifier.widthIn(max = PAGE_WIDTH), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TransferStatusCard(vm)
                    if (sum.failed > 0 || done.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (sum.failed > 0) GlassButton(t("Try failed files again"), { vm.graph.transfers.retryAllFailed() }, Modifier.weight(1f), icon = Glyph.Replay)
                        if (done.isNotEmpty()) GlassButton(t("Clear the list"), { vm.graph.transfers.clearFinished() }, Modifier.weight(1f), icon = Glyph.Clean)
                    }
                }
            }
            if (items.isEmpty()) item(key = "empty") { EmptyState(Glyph.Transfer, t("Nothing transferred yet"), t("Photos you take and files you copy from the camera are listed here, each with its result."), tone = Tone.Blue) }
            section("On the way", items.filter { it.state == TransferState.RECEIVING || it.state == TransferState.VERIFYING }, vm)
            section("Waiting", items.filter { it.state == TransferState.QUEUED }, vm)
            section("Not saved", items.filter { it.state == TransferState.FAILED }, vm)
            section("Finished", done.take(200), vm)
        }
    }
}

private fun LazyListScope.section(title: String, list: List<TransferRecord>, vm: AppViewModel) {
    if (list.isEmpty()) return
    item(key = "h_$title") { SectionHeader("${t(title)} · ${list.size}", Modifier.widthIn(max = PAGE_WIDTH)) }
    items(list, key = { it.id }) { r ->
        // Transfers move between sections (active → saved) with motion instead of jumping.
        Box(Modifier.widthIn(max = PAGE_WIDTH).animateItem(fadeInSpec = Motion.fade(), placementSpec = Motion.plain(), fadeOutSpec = Motion.fade())) { TransferRow(r, vm) }
    }
}

private fun originName(o: TransferOrigin) = when (o) {
    TransferOrigin.REMOTE_CAPTURE -> "New photo"
    TransferOrigin.CARD_IMPORT -> "Copied from the card"
    TransferOrigin.AUTO_IMPORT -> "Copied automatically"
    TransferOrigin.RECORDED_MOVIE -> "New movie"
}

@Composable
private fun TransferRow(r: TransferRecord, vm: AppViewModel) {
    val color = when (r.state) {
        TransferState.SAVED -> ScaiColors.Good; TransferState.FAILED -> ScaiColors.Bad; TransferState.RECEIVING, TransferState.VERIFYING -> ScaiColors.Info
        TransferState.DUPLICATE, TransferState.SKIPPED -> ScaiColors.TextSecondary; TransferState.QUEUED -> ScaiColors.Warn; TransferState.CANCELLED -> ScaiColors.TextTertiary
    }
    GlassCard(Modifier.fillMaxWidth().animateContentSize(Motion.plain()), padding = PaddingValues(horizontal = 16.dp, vertical = 13.dp), gap = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(r.savedName ?: r.name, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(t(originName(r.origin)), r.cameraModel.takeIf { it.isNotBlank() }, if (r.expectedSize > 0) fileSize(r.expectedSize) else null, r.destLabel?.let { t(it) }).joinToString(FACTS),
                    style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            StatusPill(t(when (r.state) {
                TransferState.SAVED -> "Saved"; TransferState.FAILED -> "Not saved"; TransferState.RECEIVING -> "Copying"; TransferState.VERIFYING -> "Checking"
                TransferState.QUEUED -> "Waiting"; TransferState.DUPLICATE -> "Already here"; TransferState.SKIPPED -> "Skipped"; TransferState.CANCELLED -> "Cancelled"
            }), color)
        }
        if (r.state == TransferState.RECEIVING || r.state == TransferState.VERIFYING) {
            LiquidProgress(r.progress)
            Text("${fileSize(r.bytes)} / ${fileSize(r.expectedSize)} · ${fileSize(r.speed)}/s", style = ScaiType.mono, color = ScaiColors.TextTertiary)
        }
        r.error?.takeIf { it.isNotBlank() }?.let { Text(t(it), style = ScaiType.caption, color = if (r.state == TransferState.FAILED) ScaiColors.Bad else ScaiColors.TextSecondary) }
        if (r.state == TransferState.SAVED && r.sha256 != null) Text(t("Checked: complete and undamaged") + " · SHA-256 ${r.sha256.take(8)}…", style = ScaiType.caption, color = ScaiColors.TextTertiary)
        if (r.state == TransferState.FAILED || r.state == TransferState.QUEUED || r.state == TransferState.RECEIVING) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.state == TransferState.FAILED && r.retryable) GlassButton(t("Try again"), { vm.graph.transfers.retry(r.id) }, icon = Glyph.Replay)
            if (r.state != TransferState.FAILED) GlassButton(t("Cancel"), { vm.graph.transfers.cancel(r.id) })
            if (r.state == TransferState.FAILED) GlassButton(t("Remove from the list"), { vm.graph.transfers.remove(r.id) })
        }
    }
}
