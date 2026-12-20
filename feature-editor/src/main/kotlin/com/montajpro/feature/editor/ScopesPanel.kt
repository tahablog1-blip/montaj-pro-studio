package com.montajpro.feature.editor

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.core.scopes.ScopeData
import com.montajpro.core.scopes.Scopes
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

private enum class ScopeKind(val label: Int) {
    HISTOGRAM(R.string.scope_histogram),
    RGB(R.string.scope_rgb),
    WAVEFORM(R.string.scope_waveform),
}

/** Short side of the copy of the preview that is measured. */
private const val SCOPE_PX = 240
private const val SCOPE_WAIT_MS = 220L

/** The preview as it is on screen, with colour and effects, copied small enough to measure. */
internal suspend fun copyPreview(view: SurfaceView?): Bitmap? {
    val surface = view ?: return null
    val w = surface.width
    val h = surface.height
    if (w <= 0 || h <= 0 || !surface.holder.surface.isValid) return null
    val scale = SCOPE_PX.toFloat() / minOf(w, h)
    val bitmap = Bitmap.createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { done ->
        runCatching {
            PixelCopy.request(surface, bitmap, { result ->
                if (done.isActive) done.resume(if (result == PixelCopy.SUCCESS) bitmap else null)
            }, Handler(Looper.getMainLooper()))
        }.onFailure { if (done.isActive) done.resume(null) }
    }
}

/** Histogram, colour histogram and waveform of the frame in the preview, read again as it changes. */
@Composable
fun ScopesPanel(preview: () -> SurfaceView?, playheadUs: Long, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(ScopeKind.HISTOGRAM) }
    var data by remember { mutableStateOf<ScopeData?>(null) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(playheadUs, again) {
        // Wait for the player to show the new frame before copying it.
        delay(SCOPE_WAIT_MS)
        val frame = copyPreview(preview()) ?: return@LaunchedEffect
        data = withContext(Dispatchers.Default) {
            val pixels = IntArray(frame.width * frame.height)
            frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
            Scopes.read(pixels, frame.width, frame.height)
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL)
            .padding(bottom = MpDimens.SpaceL).testTag("scopes-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        ToolPanelHeader(R.string.scope_title, onClose)
        MpChoiceRow(
            options = ScopeKind.entries,
            selected = kind,
            label = { stringResource(it.label) },
            onSelect = { kind = it },
            tag = { "scope-${it.name.lowercase()}" },
        )
        val shown = data
        val box = Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.small)
            .background(Color(0xFF0B0B10)).testTag("scope-canvas")
        if (shown == null) {
            Text(stringResource(R.string.scope_wait), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        } else {
            Canvas(box) {
                when (kind) {
                    ScopeKind.HISTOGRAM -> drawBars(shown.luma, Color(0xFFE5E7EB), 0.9f)
                    ScopeKind.RGB -> {
                        drawBars(shown.red, Color(0xFFEF4444), 0.5f)
                        drawBars(shown.green, Color(0xFF22C55E), 0.5f)
                        drawBars(shown.blue, Color(0xFF3B82F6), 0.5f)
                    }
                    ScopeKind.WAVEFORM -> {
                        val columns = ScopeData.WAVE_COLUMNS
                        val levels = ScopeData.LEVELS
                        val cw = size.width / columns
                        val lh = size.height / levels
                        for (c in 0 until columns) for (l in 0 until levels) {
                            val v = shown.wave[c * levels + l]
                            if (v <= 0.02f) continue
                            drawRect(
                                Color(0xFF7CFC9A).copy(alpha = v.coerceIn(0f, 1f)),
                                topLeft = Offset(c * cw, size.height - (l + 1) * lh),
                                size = Size(cw, lh),
                            )
                        }
                    }
                }
                // Lines at a quarter, half and three quarters of the light.
                for (q in 1..3) {
                    val y = size.height * q / 4f
                    val x = size.width * q / 4f
                    if (kind == ScopeKind.WAVEFORM) drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, y), Offset(size.width, y))
                    else drawLine(Color.White.copy(alpha = 0.15f), Offset(x, 0f), Offset(x, size.height))
                }
            }
            val dark = (shown.clippedDark * 100).toInt()
            val light = (shown.clippedLight * 100).toInt()
            Text(
                stringResource(R.string.scope_clipped, dark, light),
                style = MaterialTheme.typography.bodySmall,
                color = if (dark >= 5 || light >= 5) MpColors.Danger else MpColors.Muted,
                modifier = Modifier.testTag("scope-clipped"),
            )
        }
        Text(stringResource(R.string.scope_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        MpActionButton(MpIcons.Restore, stringResource(R.string.scope_refresh), { again++ }, Modifier.testTag("scope-refresh"))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(values: FloatArray, color: Color, alpha: Float) {
    if (values.isEmpty()) return
    val step = size.width / (values.size - 1).coerceAtLeast(1)
    val path = Path().apply {
        moveTo(0f, size.height)
        values.forEachIndexed { i, v -> lineTo(i * step, size.height - v.coerceIn(0f, 1f) * size.height * 0.95f) }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color.copy(alpha = alpha))
}
