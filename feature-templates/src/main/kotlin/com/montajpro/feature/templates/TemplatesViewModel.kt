package com.montajpro.feature.templates

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import com.montajpro.core.templates.MontageTemplate
import com.montajpro.rendering.TextRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Draws the pictures of the gallery's cards once and keeps them while the gallery is open. */
@HiltViewModel
class TemplatesViewModel @Inject constructor(private val renderer: TextRenderer) : ViewModel() {
    private val stills = ConcurrentHashMap<String, ImageBitmap>()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val drawing = Dispatchers.Default.limitedParallelism(1)

    fun cached(template: MontageTemplate, arabic: Boolean): ImageBitmap? = stills[key(template, arabic)]

    suspend fun still(template: MontageTemplate, arabic: Boolean): ImageBitmap = withContext(drawing) {
        stills.getOrPut(key(template, arabic)) {
            TemplateScenes.still(template, arabic, renderer, STILL_SHORT_SIDE).asImageBitmap()
        }
    }

    private fun key(template: MontageTemplate, arabic: Boolean) = "${template.id}:$arabic"

    private companion object {
        const val STILL_SHORT_SIDE = 270
    }
}
