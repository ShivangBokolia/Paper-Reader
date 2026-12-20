package app.paperreader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PositionDao {

    @Query("SELECT locatorJson FROM ReadingPosition WHERE bookId = :bookId")
    suspend fun getLocator(bookId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(position: ReadingPosition)
}
