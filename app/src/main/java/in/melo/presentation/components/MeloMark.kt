package `in`.melo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import android.graphics.BitmapFactory
import `in`.melo.R

/**
 * The Vynox mark. It swells slightly as the user pulls to refresh, and stays still otherwise.
 */
@Composable
fun MeloMark(
    refreshing: Boolean,
    pullFraction: () -> Float,
    animate: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val image = remember { BitmapFactory.decodeResource(context.resources, R.drawable.vynox_splash).asImageBitmap() }
    val semantics = if (contentDescription != null) {
        Modifier.clearAndSetSemantics { this.contentDescription = contentDescription; heading() }
    } else {
        Modifier.clearAndSetSemantics {}
    }
    Canvas(
        modifier
            .height(height)
            .aspectRatio(1f)
            .then(semantics),
    ) {
        val pull = if (refreshing || !animate) 0f else pullFraction().coerceIn(0f, 1f)
        val scale = 1f + 0.12f * pull
        drawLogo(image, scale)
    }
}

private fun DrawScope.drawLogo(image: ImageBitmap, scale: Float) {
    val side = size.minDimension * scale
    val offset = (size.minDimension - side) / 2f
    drawImage(
        image,
        dstOffset = IntOffset(offset.toInt(), offset.toInt()),
        dstSize = IntSize(side.toInt(), side.toInt()),
    )
}
