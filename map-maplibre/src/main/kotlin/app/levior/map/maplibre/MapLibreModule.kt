package app.levior.map.maplibre

import app.levior.core.map.GeocodingService
import app.levior.core.map.MapCanvasRenderer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MapLibreModule {
    @Binds
    @Singleton
    abstract fun bindMapCanvasRenderer(impl: MapLibreCanvasRenderer): MapCanvasRenderer

    @Binds
    @Singleton
    abstract fun bindGeocodingService(impl: CompositeGeocodingService): GeocodingService
}
