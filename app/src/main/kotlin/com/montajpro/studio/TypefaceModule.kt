package com.montajpro.studio

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.montajpro.rendering.TypefaceResolver
import com.montajpro.ui.CaptionFonts
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Singleton

/** Gives the renderer the same bundled fonts that the caption editor offers. */
@Module
@InstallIn(SingletonComponent::class)
object TypefaceModule {

    @Provides
    @Singleton
    fun typefaces(@ApplicationContext context: Context): TypefaceResolver {
        val cache = ConcurrentHashMap<Int, Typeface>()
        return TypefaceResolver { font, bold ->
            val entry = CaptionFonts.byId(font)
            val resource = if (bold) entry.bold else entry.regular
            cache.getOrPut(resource) {
                checkNotNull(ResourcesCompat.getFont(context, resource)) { "Bundled font ${entry.id} is missing" }
            }
        }
    }
}
