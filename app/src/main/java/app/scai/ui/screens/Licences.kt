package app.scai.ui.screens

import androidx.annotation.RawRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.scai.R
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.SheetHeader
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

/** SCAI belongs to its owner; the names of the cameras and the open-source parts do not, so each is said on its own. */
@Composable
internal fun Licences(onDismiss: () -> Unit) = GlassDialog(onDismiss, maxWidth = 520.dp) {
    @Composable fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, style = ScaiType.headline, color = ScaiColors.TextPrimary)
    @Composable fun Part(title: String, vararg lines: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Heading(title); lines.forEach { Text(it, style = ScaiType.body, color = ScaiColors.TextSecondary) } }
    SheetHeader(t("Copyright and licences"), onDismiss)
    Part("SCAI", stringResource(R.string.copyright) + ". " + t("All rights reserved."), t("Trần Đắc Nhân is the author and owner of the app, its interface and its icons."))
    Part(t("Trademarks"), t("Sony and the names of its cameras and lenses are trademarks of Sony. SCAI is an independent app, not made or endorsed by Sony."),
        t("ZEISS, SIGMA, TAMRON, VILTROX and ARRI are trademarks of the makers of these lenses. The marks in the frames only say which camera and lens were used."))
    Column {
        Heading(t("Open-source parts"))
        Licence("AndroidX, Jetpack Compose, Media3, Kotlin, Guava", "Apache License 2.0", R.raw.apache_license)
        Licence("FFmpeg 8.1.4", "LGPL 2.1. " + t("Reads video formats that the phone itself cannot read."), R.raw.ffmpeg_license)
        Licence(t("Inter typeface"), "SIL Open Font License 1.1", R.raw.inter_license)
        Licence(t("Typefaces of the frames"), "SIL Open Font License 1.1", R.raw.frame_fonts_license)
    }
}

/** One part of others in SCAI; a tap opens its licence. */
@Composable
private fun Licence(name: String, kind: String, @RawRes text: Int) = Column {
    var open by rememberSaveable { mutableStateOf(false) }; val context = LocalContext.current
    val turn by animateFloatAsState(if (open) 90f else 0f, Motion.fade(), label = "licence")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { open = !open }
            .semantics { if (open) collapse { open = false; true } else expand { open = true; true } }.padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(name, style = ScaiType.body, color = ScaiColors.TextPrimary); Text(kind, style = ScaiType.caption, color = ScaiColors.TextSecondary) }
        ScaiIcon(Glyph.ChevronRight, null, Modifier.size(18.dp).rotate(turn), tint = ScaiColors.TextTertiary)
    }
    if (open) Text(remember(text) { flowing(context.resources.openRawResource(text).bufferedReader().use { it.readText() }) }, Modifier.padding(bottom = 12.dp), style = ScaiType.caption, color = ScaiColors.TextSecondary)
}

/** Licences are broken into lines for a wide page; on a phone their paragraphs flow over its own width. */
internal fun flowing(text: String): String = buildString {
    var before = ""
    text.lines().forEachIndexed { i, line ->
        val goes = before.length > 55 && line.isNotBlank() && !line.startsWith("  ")
        if (goes) append(' ').append(line.trim()) else { if (i > 0) append('\n'); append(line.trimEnd().let { if (it.startsWith("     ")) it.trim() else it }) }
        before = line
    }
}.trim()
