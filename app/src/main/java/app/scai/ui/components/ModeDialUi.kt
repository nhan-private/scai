package app.scai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scai.core.camera.ModeKind
import app.scai.domain.ModeChoice
import app.scai.domain.ModeDial
import app.scai.domain.ModePosition
import app.scai.domain.ShootingModeController
import app.scai.ui.cameraValue
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.touchFeedback
import app.scai.ui.glass.well
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tokens

@Composable private fun name(kind: ModeKind?): String = t(kind?.label ?: "Other")

/** The variant alone, for places that show the kind beside it: "P" and not "Movie P". */
@Composable
private fun variant(c: ModeChoice): String = when (c.detail) {
    "P", "A", "S", "M", "F" -> c.detail!!
    "auto" -> t("Auto")
    "autoplus" -> t("Auto+")
    else -> cameraValue(c.label)
}

/** The mode in few letters: "P", "Video · P". */
@Composable
fun modeText(d: ModeDial): String {
    val p = d.current ?: return "–"
    return name(p.kind) + (p.current?.takeIf { it.detail != null }?.let { "\u00A0· " + variant(it) } ?: "")
}

/**
 * The mode dial of a camera without one: all its shooting modes side by side, the one it is in marked and in the middle. A mode the
 * camera only offers on its own controls is dimmed and says why. [ModeVariants] is the second row that belongs to it.
 * Over the live picture it lies on dark glass; on a page ([onPicture] false) it is sunk into its card, in the page's own colours.
 */
@Composable
fun ModeStrip(dial: ModeDial, pending: ModeChoice?, onPosition: (ModePosition) -> Unit, modifier: Modifier = Modifier, onPicture: Boolean = true, blur: Boolean = true) =
    Box(modifier) {
        val scroll = rememberScrollState()
        val middles = remember { mutableStateMapOf<Int, Int>() }
        val still = LocalScaiUi.current.reduceMotion
        val target = pending?.let { ModeKind.of(it.tag) }
        // The strip rests with the mode of now in its middle, as a dial does. It turns with the tap, not later, when the camera has answered.
        val middle = middles[dial.positions.indexOfFirst { if (target != null) it.kind == target else it.selected }]
        LaunchedEffect(middle, scroll.viewportSize) { middle?.let { val x = it - scroll.viewportSize / 2; if (still) scroll.scrollTo(x) else scroll.animateScrollTo(x, Motion.plain()) } }
        Track(onPicture, blur) {
            Row(Modifier.fadeEnds(scroll).horizontalScroll(scroll).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                dial.positions.forEachIndexed { i, p ->
                    Position(p, dial, pending != null && p.kind == target, Modifier.onPlaced { c -> middles[i] = c.boundsInParent().let { ((it.left + it.right) / 2).toInt() } }) { onPosition(p) }
                }
            }
        }
    }

/**
 * The ways to expose in the mode of now, or its scenes; nothing where there is only one. The row comes and goes when the camera has
 * answered, so it belongs where neither the modes nor the shutter move for it, or a quick second tap would hit something else: above the
 * modes where the controls stand on the bottom of the screen, below the shutter on a page, which is filled from the top.
 */
@Composable
fun ModeVariants(dial: ModeDial, pending: ModeChoice?, onChoice: (ModeChoice) -> Unit, modifier: Modifier = Modifier, onPicture: Boolean = true, blur: Boolean = true) {
    val p = dial.current?.takeIf { it.choices.size > 1 } ?: return
    Box(modifier) { if (onPicture) Track(true, blur) { Variants(p, pending, onChoice) } else Variants(p, pending, onChoice) }
}

/** What the modes lie on. */
@Composable
private fun Track(onPicture: Boolean, blur: Boolean, content: @Composable () -> Unit) =
    if (onPicture) GlassSurface(radius = Tokens.radiusPill.dp, kind = GlassKind.Overlay, blur = blur, still = true) { content() } else Box(Modifier.well(Tokens.radiusPill.dp)) { content() }

@Composable
private fun Position(p: ModePosition, dial: ModeDial, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalScaiPalette.current
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val ink by animateColorAsState(if (p.selected) palette.accentLit else palette.ink, Motion.fade(), label = "mode")
    val title = t(p.kind?.title ?: "Other modes on this camera")
    val open = p.choices.isNotEmpty() || p.selected
    val why = if (open) null else t(ShootingModeController.whyNot(dial, p))
    Box(
        modifier.touchFeedback(src, .95f).graphicsLayer { alpha = if (open) 1f else .45f; compositingStrategy = CompositingStrategy.ModulateAlpha }
            .then(if (p.selected) Modifier.well(Tokens.radiusPill.dp, on = true) else Modifier).clip(RoundedCornerShape(Tokens.radiusPill.dp))
            .clickable(src, null, role = Role.Tab) { tap(); onClick() }
            .semantics(mergeDescendants = true) { contentDescription = title; selected = p.selected; if (why != null) stateDescription = why }
            .heightIn(min = 38.dp).padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // In the margin before the word: if it took room, the strip would jump when it comes and when it goes.
        if (busy) Spinner(Modifier.offset(x = (-11).dp), size = 9.dp)
        Text(name(p.kind), style = ScaiType.headline, fontSize = 14.sp, fontWeight = if (p.selected) FontWeight.SemiBold else FontWeight.Medium, color = ink, maxLines = 1, softWrap = false)
    }
}

/** How the camera exposes in this mode, or which scene it is set for. */
@Composable
private fun Variants(p: ModePosition, pending: ModeChoice?, onChoice: (ModeChoice) -> Unit) {
    val scroll = rememberScrollState()
    Row(Modifier.fadeEnds(scroll).horizontalScroll(scroll).padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        p.choices.forEach { c -> Choice(c, p, pending, onChoice) }
    }
}

@Composable
private fun Choice(c: ModeChoice, p: ModePosition, pending: ModeChoice?, onChoice: (ModeChoice) -> Unit) {
    val name = "${name(p.kind)}: ${variant(c)}"
    GlassChip(variant(c), if (pending != null) c == pending else c == p.current, { if (c != p.current || pending != null) onChoice(c) }, Modifier.semantics { contentDescription = name })
}

/** Small button with the mode of now, for windows without room for the [ModeStrip]. It opens the [ModePanel]. */
@Composable
fun ModeButton(dial: ModeDial, busy: Boolean, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, blur: Boolean = true) {
    val p = LocalScaiPalette.current
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val value = modeText(dial); val title = t("Shooting mode")
    GlassSurface(modifier.touchFeedback(src, Tokens.pressTile, 16.dp), radius = 16.dp, kind = GlassKind.Overlay, blur = blur) {
        Column(
            Modifier.then(if (open) Modifier.well(16.dp, on = true) else Modifier).clickable(src, null, role = Role.Button) { tap(); onClick() }
                .semantics(mergeDescendants = true) { contentDescription = "$title: $value"; selected = open }
                .heightIn(min = 44.dp).widthIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(t("Mode"), style = ScaiType.label, fontSize = 10.sp, lineHeight = 12.sp, color = p.ink2, maxLines = 1)
                if (busy) Spinner(size = 9.dp)
            }
            Text(value, style = ScaiType.headline, fontSize = 12.5.sp, lineHeight = 15.sp, color = if (open) p.accent else p.ink, maxLines = 1, softWrap = false,
                // Beside the picture the button has a fixed width: larger letters or a longer name get smaller instead of losing their end.
                autoSize = TextAutoSize.StepBased(7.sp, 12.5.sp, .5.sp))
        }
    }
}

/** All shooting modes at once, sorted by what they are for. */
@Composable
fun ModePanel(dial: ModeDial, pending: ModeChoice?, onPosition: (ModePosition) -> Unit, onChoice: (ModeChoice) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) =
    GlassSurface(modifier.widthIn(max = 620.dp).fillMaxWidth(), radius = 26.dp, kind = GlassKind.Panel) {
        Column(Modifier.padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    ControlTitle(t("Shooting mode"), !dial.changeable, pending != null)
                    Text(modeText(dial), style = ScaiType.display, color = ScaiColors.TextPrimary, maxLines = 1)
                }
                GlassIconButton(Glyph.Close, t("Close"), onClose, size = 36.dp)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val (open, closed) = dial.positions.partition { it.choices.isNotEmpty() || it.selected }
                val (one, many) = open.partition { it.choices.size < 2 }
                if (one.isNotEmpty()) Chips(null) { one.forEach { p -> GlassChip(name(p.kind), p.selected, { onPosition(p) }) } }
                many.forEach { p -> Chips(p.kind?.title ?: "Other modes on this camera") { p.choices.forEach { c -> Choice(c, p, pending, onChoice) } } }
                if (closed.isNotEmpty()) {
                    Chips("Only on the camera") { closed.forEach { p -> GlassChip(name(p.kind), false, { onPosition(p) }, Modifier.graphicsLayer { alpha = .5f }) } }
                }
            }
        }
    }

@Composable
private fun Chips(title: String?, chips: @Composable () -> Unit) {
    if (title != null) Text(t(title), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { chips() }
}
