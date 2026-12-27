package app.mystery0.nodeflow.core.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import app.mystery0.nodeflow.core.model.ImageShareTarget

@Composable
internal fun ImageShareEffect(
    target: ImageShareTarget?,
    error: String?,
    onTargetConsumed: () -> Unit,
    onErrorConsumed: () -> Unit,
) {
    val context = LocalContext.current
    if (target != null) {
        LaunchedEffect(target) {
            val uri = target.contentUri.toUri()
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = target.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("Image", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(Intent.createChooser(intent, "分享图片"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "无法打开分享面板", Toast.LENGTH_SHORT).show()
            }
            onTargetConsumed()
        }
    }
    if (error != null) {
        LaunchedEffect(error) {
            Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            onErrorConsumed()
        }
    }
}
