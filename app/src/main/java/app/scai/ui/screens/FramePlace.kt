package app.scai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.scai.core.frames.Control
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.Letters
import app.scai.core.frames.Spot
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassChip
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where the mark lies on the picture: nine places, laid out as on the picture itself, each with a sketch of the mark. */
@Composable
internal fun PlaceTab(vm: AppViewModel, style: FrameStyle, template: FrameTemplate) {
    val frames = vm.graph.frames; val now = style.spot ?: template.spot; val shape = RoundedCornerShape(17.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.clip(shape).background(Color.White.copy(alpha = .06f)).border(1.dp, Color.White.copy(alpha = .16f), shape).padding(5.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spot.entries.chunked(3).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { line.forEach { s -> Place(s, s == now) { frames.edit { it.copy(spot = s) } } } }
            }
        }
        val glass = Control.GLASS in template.uses
        if (style.spot != null || !glass && style.letters != Letters.AUTO) GlassChip(t("As designed"), false, { frames.edit { it.copy(spot = null, letters = if (glass) it.letters else Letters.AUTO) } }, icon = Glyph.Restore)
    }
}

/** How much the glass of a frame lets through, from a milky pane to one that shows the photo as it is. */
@Composable
internal fun GlassTab(vm: AppViewModel, style: FrameStyle) {
    val frames = vm.graph.frames
    Column(Modifier.fillMaxWidth().padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Size(t("Glass transparency"), style.glass) { v -> frames.edit { it.copy(glass = v) } }
        Text(t("Left is milky, right is clear. The clearer the glass, the stronger the soft edge of the letters, so that they stay readable."), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        if (style.glass != .5f || style.letters != Letters.AUTO) GlassChip(t("As designed"), false, { frames.edit { it.copy(glass = .5f, letters = Letters.AUTO) } }, icon = Glyph.Restore)
    }
}

@Composable
private fun Place(spot: Spot, on: Boolean, onClick: () -> Unit) {
    val name = t(spot.label); val ground by animateColorAsState(if (on) Color(0xF2FFFFFF) else Color(0x12FFFFFF), Motion.fade(), label = "place"); val ink by animateColorAsState(if (on) Color(0xFF12151C) else Color(0x8CFFFFFF), Motion.fade(), label = "mark")
    Box(
        Modifier.size(76.dp, 44.dp).clip(RoundedCornerShape(12.dp)).background(ground).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }.padding(horizontal = 11.dp, vertical = 9.dp),
        contentAlignment = BiasAlignment(spot.x * 2 - 1, spot.y * 2 - 1),
    ) {
        Column(horizontalAlignment = BiasAlignment.Horizontal(spot.x * 2 - 1), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.size(11.dp, 2.5.dp).clip(CircleShape).background(ink.copy(alpha = ink.alpha * .7f))); Box(Modifier.size(23.dp, 4.dp).clip(CircleShape).background(ink))
        }
    }
}

/** Photos that came through a messenger and many videos do not name their camera, and a frame that shows one stays empty there. The camera that SCAI knows from before is one tap away. */
@Composable
internal fun NamelessNote(vm: AppViewModel, photo: FramePhoto?, style: FrameStyle, onChoose: () -> Unit) {
    val frames = vm.graph.frames; val memory by frames.memory.collectAsState(); val session by vm.session.collectAsState()
    val empty by produceState(false, photo?.key, photo?.info, style) { value = photo != null && withContext(Dispatchers.Default) { frames.renderer.nameless(photo, style) } }
    if (photo == null || !empty || photo.info.cameraName != null) return
    val mine = GearDatabase.body(session?.identity?.model) ?: GearDatabase.body(memory.body)
    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("This file does not name its camera."), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
        if (mine != null) GlassChip(mine.label, false, { frames.details(photo.info.with(mine, photo.file)) }, icon = Glyph.Camera)
        GlassChip(if (mine == null) t("Choose the camera") else t("Another camera"), false, onChoose, icon = if (mine == null) Glyph.Camera else null)
    }
}
