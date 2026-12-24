package app.paperreader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HighlightDao {

    @Query("SELECT * FROM Highlight WHERE bookId = :bookId ORDER BY progression ASC")
    fun observeForBook(bookId: String): Flow<List<Highlight>>

    @Insert
    suspend fun insert(highlight: Highlight)

    @Query("DELETE FROM Highlight WHERE id = :id")
    suspend fun deleteById(id: String)
}
