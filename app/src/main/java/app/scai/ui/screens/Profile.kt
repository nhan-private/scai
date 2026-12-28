package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.SamplePhoto
import app.scai.ui.AppViewModel
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.Chevron
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassTextField
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The person's name and portrait, once for all frames that show them. Both stay on this phone. */
@Composable
internal fun ProfileCard(vm: AppViewModel) {
    val memory by vm.graph.frames.memory.collectAsState(); var open by rememberSaveable { mutableStateOf(false) }
    GlassCard(padding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.padding(16.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            Portrait(vm, memory.author, 58.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(memory.author.ifBlank { t("Add your name and portrait") }, style = if (memory.author.isBlank()) ScaiType.headline else ScaiType.title, color = ScaiColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(t("Shown on frames that carry a name"), style = ScaiType.caption, color = ScaiColors.TextSecondary)
            }
            Chevron()
        }
    }
    if (open) ProfileDialog(vm) { open = false }
}

/** The portrait in a circle; without one the first letter of the name as in the frames, and without a name an outline. */
@Composable
private fun Portrait(vm: AppViewModel, name: String, side: Dp) {
    val frames = vm.graph.frames; val memory by frames.memory.collectAsState(); val p = LocalScaiPalette.current
    val picture by produceState<Bitmap?>(null, memory.avatar) { value = withContext(Dispatchers.IO) { frames.pictures.own(memory.avatar) } }
    val letter = name.trim().split(' ').last().take(1).uppercase()
    Box(Modifier.size(side).clip(CircleShape).background(Brush.linearGradient(listOf(p.accentHi, p.accentLo))).border(1.dp, Color.White.copy(alpha = .28f), CircleShape), contentAlignment = Alignment.Center) {
        val b = picture
        when {
            b != null -> Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            letter.isNotEmpty() -> Text(letter, fontSize = with(LocalDensity.current) { (side * .42f).toSp() }, fontWeight = FontWeight.SemiBold, fontFamily = ScaiType.title.fontFamily, color = Color.White)
            else -> ScaiIcon(Glyph.Person, null, Modifier.size(side * .52f), tint = Color.White)
        }
    }
}

@Composable
private fun ProfileDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val frames = vm.graph.frames; val memory by frames.memory.collectAsState()
    var name by rememberSaveable { mutableStateOf(memory.author) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) frames.addPicture(uri, cut = false) { frames.avatar(it) } }
    fun choose() = pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    // What was written is kept, however the dialog is closed.
    fun done() { if (name.trim() != memory.author) frames.author(name.trim()); onDismiss() }
    GlassDialog(::done, maxWidth = 420.dp) {
        DialogTitle(t("Your name and portrait"))
        val chips: @Composable (Modifier) -> Unit = { m ->
            FlowRow(m, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip(if (memory.avatar == null) t("Choose a portrait") else t("Another portrait"), false, ::choose, icon = Glyph.ImageAdd)
                if (memory.avatar != null) GlassChip(t("Remove"), false, { frames.avatar(null) })
            }
        }
        // Large letters need the whole width.
        if (LocalDensity.current.fontScale >= 1.4f) { Portrait(vm, name, 76.dp); chips(Modifier.fillMaxWidth()) }
        else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Portrait(vm, name, 76.dp); chips(Modifier.weight(1f)) }
        GlassTextField(name, { if (it.length <= 40) name = it }, t("Name"), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { done() }))
        Example(vm, name.trim())
        Text(t("Both stay on this phone and appear only on frames that carry a name."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        GlassButton(t("Done"), ::done, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
    }
}

/** A frame with this name and portrait, drawn a moment after the last letter was written. */
@Composable
private fun Example(vm: AppViewModel, name: String) {
    val frames = vm.graph.frames; val memory by frames.memory.collectAsState(); val context = LocalContext.current; val f = FrameTemplates["author_card"]
    val picture by produceState<Bitmap?>(null, name, memory.avatar) {
        if (value != null) delay(250)
        // Its lower left part, where the name stands, large enough to read.
        value = try {
            val whole = withContext(Dispatchers.Default) { SamplePhoto.of(context, f) }.let { frames.thumbnail(it, frames.designed(f, memory.copy(author = name)), 1500, 1500) }
            withContext(Dispatchers.Default) { val w = whole.width * 11 / 20; val h = w * 9 / 20; Bitmap.createBitmap(whole, 0, whole.height - h, w, h) }
        } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        picture?.let { Image(it.asImageBitmap(), t("Example: %s", t(f.title)), Modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height).clip(RoundedCornerShape(14.dp)).border(1.dp, LocalScaiPalette.current.ink3.copy(alpha = .25f), RoundedCornerShape(14.dp)), contentScale = ContentScale.Fit) }
    }
}
