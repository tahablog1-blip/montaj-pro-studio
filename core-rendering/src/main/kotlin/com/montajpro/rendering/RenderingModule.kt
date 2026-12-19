package com.montajpro.rendering

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** The app module supplies [TypefaceResolver], since it owns the bundled fonts. */
@Module
@InstallIn(SingletonComponent::class)
object RenderingModule {
    @Provides
    @Singleton
    fun textRenderer(typefaces: TypefaceResolver): TextRenderer = TextRenderer(typefaces)

    @Provides
    @Singleton
    fun graphicRenderer(typefaces: TypefaceResolver): GraphicRenderer = GraphicRenderer(typefaces)

    @Provides
    @Singleton
    fun overlayFrames(@ApplicationContext context: Context): OverlayFrames = OverlayFrames(context)

    @Provides
    @Singleton
    fun compositionFactory(
        @ApplicationContext context: Context,
        textRenderer: TextRenderer,
        graphics: GraphicRenderer,
        overlays: OverlayFrames,
    ): CompositionFactory {
        val waveforms = com.montajpro.audio.WaveformExtractor(context)
        return CompositionFactory(textRenderer, graphics, overlays, waveforms::peaksBlocking)
    }

    @Provides
    @Singleton
    fun shaderThumbnailer(): ShaderThumbnailer = ShaderThumbnailer()

    @Provides
    @Singleton
    fun exportEngine(@ApplicationContext context: Context, compositions: CompositionFactory): ExportEngine =
        ExportEngine(context, compositions)
}
