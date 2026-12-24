package app.paperreader.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Verifies [MIGRATION_1_2] against the real exported v1 schema
 * (`app/schemas/app.paperreader.data.PaperDatabase/1.json`): a v1 database with an
 * existing [Book] row must migrate to v2 and accept a [Highlight] referencing that book.
 */
@RunWith(RobolectricTestRunner::class)
class PaperDatabaseMigrationTest {

    private val testDbName = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PaperDatabase::class.java,
    )

    @Test
    fun migrate1To2_addsHighlightTable() = runTest {
        val bookId = "sha256-deadbeef"
        helper.createDatabase(testDbName, 1).apply {
            execSQL(
                "INSERT INTO Book (id, title, author, format, filePath, coverPath, addedAt, lastOpenedAt, progress, finished) " +
                    "VALUES ('$bookId', 'Test Title', 'Test Author', 'EPUB', '/storage/books/$bookId.epub', NULL, 1000, NULL, 0.0, 0)",
            )
            close()
        }

        helper.runMigrationsAndValidate(testDbName, 2, true, MIGRATION_1_2)

        val migratedDb = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            PaperDatabase::class.java,
            testDbName,
        ).addMigrations(MIGRATION_1_2).build()

        migratedDb.highlightDao().insert(
            Highlight(
                id = "highlight-1",
                bookId = bookId,
                locatorJson = "{}",
                text = "highlighted text",
                chapterTitle = "Chapter 1",
                progression = 0.1,
                createdAt = 2_000L,
            ),
        )

        val highlights = migratedDb.highlightDao().observeForBook(bookId).first()
        assertThat(highlights).hasSize(1)
        assertThat(highlights.single().bookId).isEqualTo(bookId)

        migratedDb.close()
    }
}
