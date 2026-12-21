package com.montajpro.studio

import com.montajpro.core.domain.ProjectRepository
import com.montajpro.media.PictureStore
import com.montajpro.media.stock.CreditStore
import com.montajpro.media.stock.StockCatalog
import com.montajpro.media.stock.StockDownloader
import com.montajpro.rendering.GraphicRenderer
import com.montajpro.rendering.TextRenderer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Lets the instrumented tests read what was really saved and draw as the app draws. Debug builds only. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface InspectionEntryPoint {
    fun projects(): ProjectRepository
    fun graphics(): GraphicRenderer
    fun pictures(): PictureStore
    fun stockCatalog(): StockCatalog
    fun stockDownloader(): StockDownloader
    fun credits(): CreditStore
    fun textRenderer(): TextRenderer
}
