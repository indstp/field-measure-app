package com.fieldmate.app.ui.map

import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex

enum class MapLayer(val label: String) {
    SATELLITE("Satellite"),
    HYBRID("Hybrid"),
    STREET("Street"),
    TERRAIN("Terrain"),
}

/** ArcGIS REST tiles use the {z}/{y}/{x} order. */
private class EsriTileSource(name: String, maxZoom: Int, service: String, copyright: String) :
    OnlineTileSourceBase(
        name, 0, maxZoom, 256, "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/$service/MapServer/tile/"),
        copyright,
    ) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        baseUrl + MapTileIndex.getZoom(pMapTileIndex) + "/" +
            MapTileIndex.getY(pMapTileIndex) + "/" + MapTileIndex.getX(pMapTileIndex)
}

object TileSources {
    val satellite: ITileSource = EsriTileSource(
        "EsriWorldImagery", 19, "World_Imagery",
        "Imagery © Esri, Maxar, Earthstar Geographics",
    )
    val labels: ITileSource = EsriTileSource(
        "EsriPlaces", 19, "Reference/World_Boundaries_and_Places",
        "Labels © Esri",
    )
    val roads: ITileSource = EsriTileSource(
        "EsriTransportation", 19, "Reference/World_Transportation",
        "Roads © Esri",
    )

    fun base(layer: MapLayer): ITileSource = when (layer) {
        MapLayer.SATELLITE, MapLayer.HYBRID -> satellite
        MapLayer.STREET -> TileSourceFactory.MAPNIK
        MapLayer.TERRAIN -> TileSourceFactory.OpenTopo
    }
}
