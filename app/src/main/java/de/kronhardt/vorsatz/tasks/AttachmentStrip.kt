package de.kronhardt.vorsatz.tasks

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp

/** Image attachments of a task (D-52): thumbnails, tap to open in a viewer, optional remove. */
@Composable
fun AttachmentStrip(items: List<DraftAttachment>, onRemove: ((String) -> Unit)?) {
    val context = LocalContext.current
    val store = (context.applicationContext as VorsatzApp).attachments
    val openLabel = stringResource(R.string.attachment_open)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, a ->
            val imageCd = stringResource(R.string.attachment_cd, i + 1, items.size)
            Box {
                Thumb(a.fileName, Modifier.size(88.dp).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = imageCd }
                    .clickable(onClickLabel = openLabel, role = Role.Image) {
                    val view = Intent(Intent.ACTION_VIEW).setDataAndType(store.shareUri(a.fileName), a.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try { context.startActivity(view) } catch (_: ActivityNotFoundException) { }
                })
                if (onRemove != null) IconButton(
                    onClick = { onRemove(a.fileName) },
                    modifier = Modifier.align(Alignment.TopEnd).size(48.dp),   // 48 dp touch target (FR-UI-5)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_close), stringResource(R.string.attachment_remove_n, i + 1),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), CircleShape).padding(4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Thumb(fileName: String, modifier: Modifier) {
    val store = (LocalContext.current.applicationContext as VorsatzApp).attachments
    val px = with(LocalDensity.current) { 88.dp.roundToPx() }
    var bmp by remember(fileName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(fileName) { bmp = store.thumbnail(fileName, px)?.asImageBitmap() }
    val b = bmp
    if (b != null) Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    else Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
}

