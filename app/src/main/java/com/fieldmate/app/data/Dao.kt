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

    /** Deletes a folder. Its files either move to "Unfiled" or are deleted too. */
    @Transaction
    suspend fun deleteFolder(id: Long, deleteContents: Boolean) {
        if (deleteContents) deleteShapesInFolder(id) else unfileShapes(id)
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

    @Update
    suspend fun updateShape(shape: ShapeEntity)

    @Update
    suspend fun updateShapes(shapes: List<ShapeEntity>)

    @Query("DELETE FROM shapes WHERE id IN (:ids)")
    suspend fun deleteShapes(ids: List<Long>)

    @Query("UPDATE shapes SET folderId = :folderId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun moveShapes(ids: List<Long>, folderId: Long?, now: Long = System.currentTimeMillis())
}
