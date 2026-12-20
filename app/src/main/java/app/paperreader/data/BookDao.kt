package app.paperreader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    @Query("SELECT * FROM Book")
    fun observeBooks(): Flow<List<Book>>

    @Query("SELECT * FROM Book WHERE id = :id")
    suspend fun get(id: String): Book?

    @Query("SELECT EXISTS(SELECT 1 FROM Book WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: Book)

    @Query("DELETE FROM Book WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        "UPDATE Book SET progress = :progress, lastOpenedAt = :lastOpenedAt, finished = :finished " +
            "WHERE id = :id",
    )
    suspend fun updateProgress(id: String, progress: Float, lastOpenedAt: Long, finished: Boolean)
}
