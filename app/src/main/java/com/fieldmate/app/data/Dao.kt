package com.fieldmate.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FieldDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    suspend fun getFolders(): List<FolderEntity>

    @Insert
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun renameFolder(id: Long, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolderRow(id: Long)

    @Query("UPDATE shapes SET folderId = NULL WHERE folderId = :id")
    suspend fun unfileShapes(id: Long)

    @Query("DELETE FROM shapes WHERE folderId = :id")
    suspend fun deleteShapesInFolder(id: Long)

    @Query("DELETE FROM placemarks WHERE shapeId IN (SELECT id FROM shapes WHERE folderId = :id)")
    suspend fun deletePlacemarksInFolder(id: Long)

    /** Deletes a folder. Its files either move to "Unfiled" or are deleted too. */
    @Transaction
    suspend fun deleteFolder(id: Long, deleteContents: Boolean) {
        if (deleteContents) { deletePlacemarksInFolder(id); deletePhotosInFolder(id); deleteValuesInFolder(id); deleteShapesInFolder(id) } else unfileShapes(id)
        deleteFolderRow(id)
    }

    @Query("SELECT * FROM shapes ORDER BY updatedAt DESC")
    fun observeShapes(): Flow<List<ShapeEntity>>

    @Query("SELECT * FROM shapes")
    suspend fun getAllShapes(): List<ShapeEntity>

    @Query("SELECT * FROM shapes WHERE id = :id")
    suspend fun getShape(id: Long): ShapeEntity?

    @Query("SELECT * FROM shapes WHERE id IN (:ids)")
    suspend fun getShapes(ids: List<Long>): List<ShapeEntity>

    @Insert
    suspend fun insertShape(shape: ShapeEntity): Long

    @Insert
    suspend fun insertShapes(shapes: List<ShapeEntity>): List<Long>

    /** Saves [shapes] in a new folder, all or nothing, and returns their ids. */
    @Transaction
    suspend fun insertInNewFolder(folder: FolderEntity, shapes: List<ShapeEntity>): List<Long> {
        val id = insertFolder(folder)
        return insertShapes(shapes.map { it.copy(folderId = id) })
    }

    @Update
    suspend fun updateShape(shape: ShapeEntity)

    @Update
    suspend fun updateShapes(shapes: List<ShapeEntity>)

    @Query("DELETE FROM shapes WHERE id IN (:ids)")
    suspend fun deleteShapeRows(ids: List<Long>)

    @Transaction
    suspend fun deleteShapes(ids: List<Long>) {
        deletePlacemarksForShapes(ids)
        deletePhotosForShapes(ids)
        deleteValuesForShapes(ids)
        deleteShapeRows(ids)
    }

    // ---- Photos (files are removed by PhotoStore.cleanUp) ----

    @Query("SELECT shapeId, COUNT(*) AS count FROM photos GROUP BY shapeId")
    fun observePhotoCounts(): Flow<List<PhotoCount>>

    @Query("SELECT * FROM photos WHERE shapeId = :shapeId ORDER BY createdAt, id")
    fun observePhotos(shapeId: Long): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE shapeId IN (:shapeIds) ORDER BY shapeId, createdAt, id")
    suspend fun getPhotos(shapeIds: List<Long>): List<PhotoEntity>

    @Query("SELECT * FROM photos")
    suspend fun getAllPhotos(): List<PhotoEntity>

    @Insert
    suspend fun insertPhotos(items: List<PhotoEntity>): List<Long>

    @Query("DELETE FROM photos WHERE id = :id")
    suspend fun deletePhoto(id: Long)

    @Query("DELETE FROM photos WHERE shapeId IN (:ids)")
    suspend fun deletePhotosForShapes(ids: List<Long>)

    @Query("DELETE FROM photos WHERE shapeId IN (SELECT id FROM shapes WHERE folderId = :id)")
    suspend fun deletePhotosInFolder(id: Long)

    // ---- Land value history ----

    @Query("SELECT * FROM land_values WHERE shapeId = :shapeId ORDER BY date, id")
    fun observeValues(shapeId: Long): Flow<List<LandValueEntity>>

    @Query("SELECT * FROM land_values ORDER BY date, id")
    fun observeAllValues(): Flow<List<LandValueEntity>>

    @Query("SELECT * FROM land_values WHERE shapeId IN (:shapeIds) ORDER BY date, id")
    suspend fun getValues(shapeIds: List<Long>): List<LandValueEntity>

    @Insert
    suspend fun insertValues(items: List<LandValueEntity>): List<Long>

    @Update
    suspend fun updateValue(item: LandValueEntity)

    @Query("DELETE FROM land_values WHERE id = :id")
    suspend fun deleteValue(id: Long)

    @Query("DELETE FROM land_values WHERE shapeId IN (:ids)")
    suspend fun deleteValuesForShapes(ids: List<Long>)

    @Query("DELETE FROM land_values WHERE shapeId IN (SELECT id FROM shapes WHERE folderId = :id)")
    suspend fun deleteValuesInFolder(id: Long)

    // ---- Placemarks ----

    @Query("SELECT shapeId, COUNT(*) AS count FROM placemarks GROUP BY shapeId")
    fun observePlacemarkCounts(): Flow<List<PlacemarkCount>>

    @Query("SELECT * FROM placemarks WHERE shapeId = :shapeId ORDER BY sortOrder, id")
    fun observePlacemarks(shapeId: Long): Flow<List<PlacemarkEntity>>

    @Query("SELECT * FROM placemarks WHERE shapeId IN (:shapeIds) ORDER BY shapeId, sortOrder, id")
    suspend fun getPlacemarks(shapeIds: List<Long>): List<PlacemarkEntity>

    @Insert
    suspend fun insertPlacemarks(items: List<PlacemarkEntity>): List<Long>

    @Update
    suspend fun updatePlacemark(item: PlacemarkEntity)

    @Query("DELETE FROM placemarks WHERE id = :id")
    suspend fun deletePlacemark(id: Long)

    @Query("DELETE FROM placemarks WHERE shapeId IN (:ids)")
    suspend fun deletePlacemarksForShapes(ids: List<Long>)

    @Query("UPDATE shapes SET folderId = :folderId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun moveShapes(ids: List<Long>, folderId: Long?, now: Long = System.currentTimeMillis())

    // ---- GPS camera photos ----

    @Query("SELECT * FROM gps_photos ORDER BY takenAt DESC, id DESC")
    fun observeGeoPhotos(): Flow<List<GeoPhotoEntity>>

    @Query("SELECT * FROM gps_photos ORDER BY takenAt, id")
    suspend fun getAllGeoPhotos(): List<GeoPhotoEntity>

    @Insert
    suspend fun insertGeoPhoto(item: GeoPhotoEntity): Long

    @Insert
    suspend fun insertGeoPhotos(items: List<GeoPhotoEntity>): List<Long>

    @Query("DELETE FROM gps_photos WHERE id = :id")
    suspend fun deleteGeoPhoto(id: Long)
}
