package com.montajpro.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

/** Shows a real frame from the file, or an icon while loading or when it cannot be read. */
@Composable
fun MpThumbnail(
    key: Any,
    load: suspend () -> Bitmap?,
    modifier: Modifier = Modifier,
    placeholder: ImageVector = MpIcons.Image,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key) { value = load() }
    Box(modifier.background(MpColors.SurfaceHigh), contentAlignment = Alignment.Center) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(placeholder, contentDescription = null, tint = MpColors.Muted, modifier = Modifier.size(24.dp))
        }
    }
}
