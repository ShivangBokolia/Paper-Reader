package app.paperreader.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [Book::class, ReadingPosition::class],
    version = 1,
    exportSchema = true,
)
abstract class PaperDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun positionDao(): PositionDao
}
