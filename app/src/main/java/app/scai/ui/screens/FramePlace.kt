package app.scai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.scai.core.frames.Category
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.Letters
import app.scai.core.frames.Spot
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassChip
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

/** Where the mark lies on the picture: nine places, laid out as on the picture itself, each with a sketch of the mark. */
@Composable
internal fun ColumnScope.PlaceTab(vm: AppViewModel, style: FrameStyle, template: FrameTemplate) {
    val frames = vm.graph.frames; val now = style.spot ?: template.spot; val shape = RoundedCornerShape(17.dp)
    Column(Modifier.align(Alignment.CenterHorizontally).clip(shape).background(Color.White.copy(alpha = .06f)).border(1.dp, Color.White.copy(alpha = .16f), shape).padding(5.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Spot.entries.chunked(3).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { line.forEach { s -> Place(s, s == now) { frames.edit { it.copy(spot = s) } } } }
        }
    }
    if (style.spot != null || style.letters != Letters.AUTO) GlassChip(t("As designed"), false, { frames.edit { it.copy(spot = null, letters = Letters.AUTO) } }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), icon = Glyph.Restore)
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

/** A frame that says what a picture was shot on needs a camera; some files do not name theirs. */
@Composable
internal fun NamelessNote(photo: FramePhoto?, template: FrameTemplate, onChoose: () -> Unit) {
    if (photo == null || template.category != Category.SHOT_ON || photo.info.cameraName != null) return
    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("This file does not name its camera."), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
        GlassChip(t("Choose the camera"), false, onChoose, icon = Glyph.Camera)
    }
}
