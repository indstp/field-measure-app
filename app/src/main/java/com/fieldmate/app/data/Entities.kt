package com.fieldmate.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fieldmate.app.geo.LatLng

enum class ShapeType { AREA, DISTANCE, POINT }

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "shapes", indices = [Index("folderId")])
data class ShapeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    /** One of [ShapeType] names. */
    val type: String,
    /** Points encoded with [PointCodec]. */
    val points: String,
    val color: Int,
    val folderId: Long? = null,
    /** Comma separated tags. */
    val tags: String = "",
    val areaSqM: Double = 0.0,
    val lengthM: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Field details: owner's name, crop grown, and survey / khasra / parcel number. */
    @androidx.room.ColumnInfo(defaultValue = "") val owner: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val crop: String = "",
    @androidx.room.ColumnInfo(defaultValue = "") val surveyNo: String = "",
) {
    val hasDetails: Boolean get() = owner.isNotBlank() || crop.isNotBlank() || surveyNo.isNotBlank()
    val shapeType: ShapeType get() = runCatching { ShapeType.valueOf(type) }.getOrDefault(ShapeType.AREA)
    val latLngs: List<LatLng> get() = PointCodec.decode(points)
    val tagList: List<String> get() = Tags.parse(tags)
}

object PointCodec {
    /** Stores points as "lng,lat lng,lat ..." (same order as KML). */
    fun encode(points: List<LatLng>): String = points.joinToString(" ") { "${it.lng},${it.lat}" }

    fun decode(text: String): List<LatLng> = text.trim().split(Regex("\\s+")).mapNotNull { pair ->
        val parts = pair.split(",")
        if (parts.size < 2) return@mapNotNull null
        val lng = parts[0].toDoubleOrNull() ?: return@mapNotNull null
        val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
        LatLng(lat, lng)
    }
}

object Tags {
    fun parse(text: String): List<String> =
        text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    fun join(tags: List<String>): String = tags.joinToString(", ")
}

/** A named, numbered point attached to a saved shape (for example a numbered corner). */
@Entity(tableName = "placemarks", indices = [Index("shapeId")])
data class PlacemarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shapeId: Long,
    val name: String,
    val lat: Double,
    val lng: Double,
    val sortOrder: Int,
    /** Index of the shape corner this placemark marks, or null for a free point. */
    val cornerIndex: Int? = null,
    val notes: String = "",
)

data class PlacemarkCount(val shapeId: Long, val count: Int)

/** A photo attached to a field. [fileName] is inside the app's private "photos" folder. */
@Entity(tableName = "photos", indices = [Index("shapeId")])
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shapeId: Long,
    val fileName: String,
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class PhotoCount(val shapeId: Long, val count: Int)

/** What a value entry is based on. */
enum class ValueKind(val label: String) {
    PURCHASE("Bought for"),
    MARKET("Market price"),
    GOVERNMENT("Government / circle rate"),
    OFFER("Offer received"),
    SOLD("Sold for"),
    ESTIMATE("My estimate"),
}

/** The land price of a field on one date, kept so the value can be followed over time. */
@Entity(tableName = "land_values", indices = [Index("shapeId")])
data class LandValueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val shapeId: Long,
    /** Day the price applies to, in milliseconds. */
    val date: Long,
    /** Price per [rateUnit] (an AreaUnit name). */
    val rate: Double,
    val rateUnit: String,
    val currency: String,
    val kind: String = ValueKind.MARKET.name,
    val note: String = "",
) {
    val valueKind get() = runCatching { ValueKind.valueOf(kind) }.getOrDefault(ValueKind.MARKET)
}

/**
 * A photo taken with the GPS camera. The picture in [fileName] (inside the app's private
 * "gps_photos" folder) already has the location stamp drawn on it and GPS tags in its EXIF.
 */
@Entity(tableName = "gps_photos")
data class GeoPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val lat: Double,
    val lng: Double,
    /** GPS accuracy radius in metres, when known. */
    val accuracyM: Double? = null,
    val altitudeM: Double? = null,
    /** Short place name, such as "Almora, Uttarakhand, India". */
    val place: String = "",
    /** Full street address, when the phone could look it up. */
    val address: String = "",
    val note: String = "",
    val takenAt: Long = System.currentTimeMillis(),
)
