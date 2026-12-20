package app.paperreader.library

import app.paperreader.data.Book
import java.text.Collator
import java.util.Locale

/** Which books show in the library grid/list. The Collections tab arrives in Plan 5. */
enum class LibraryFilter { ALL, BOOKS, DOCUMENTS }

/** How the visible books are ordered. */
enum class LibrarySort { RECENT, TITLE, AUTHOR, DATE_ADDED }

/**
 * Orders books for display under [sort].
 *
 * RECENT (the default) puts books by [Book.lastOpenedAt] descending, with
 * never-opened books (`lastOpenedAt == null`) sorted after every opened book
 * regardless of when they were added; ties (including ties among
 * never-opened books, which all share a null `lastOpenedAt`) break by
 * [Book.addedAt] descending.
 *
 * TITLE and AUTHOR compare with a [Collator] at [Collator.PRIMARY] strength
 * in the default locale, so sorting ignores case and accents (e.g. "émile",
 * "Apple", "zebra" sorts as "Apple", "émile", "zebra").
 *
 * DATE_ADDED sorts by [Book.addedAt] descending.
 */
fun List<Book>.sortedFor(sort: LibrarySort): List<Book> = when (sort) {
    LibrarySort.RECENT -> sortedWith(
        compareByDescending<Book> { it.lastOpenedAt != null }
            .thenByDescending { it.lastOpenedAt ?: Long.MIN_VALUE }
            .thenByDescending { it.addedAt },
    )
    LibrarySort.TITLE -> sortedWithCollator { it.title }
    LibrarySort.AUTHOR -> sortedWithCollator { it.author }
    LibrarySort.DATE_ADDED -> sortedByDescending { it.addedAt }
}

private fun List<Book>.sortedWithCollator(selector: (Book) -> String): List<Book> {
    val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
    return sortedWith(Comparator { a, b -> collator.compare(selector(a), selector(b)) })
}
