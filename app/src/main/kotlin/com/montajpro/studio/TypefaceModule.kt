package com.montajpro.studio

import android.content.Context
import com.montajpro.rendering.TypefaceResolver
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.CaptionTypefaces
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Gives the renderer the same bundled fonts that the caption editor offers. */
@Module
@InstallIn(SingletonComponent::class)
object TypefaceModule {

    @Provides
    @Singleton
    fun typefaces(@ApplicationContext context: Context): TypefaceResolver =
        TypefaceResolver { font, bold -> CaptionTypefaces.load(context, CaptionFonts.byId(font), bold) }
}
