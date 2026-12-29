package com.gbz.pocketscan

import com.gbz.pocketscan.data.local.DocumentListItem
import com.gbz.pocketscan.data.repository.DocumentSorter
import com.gbz.pocketscan.data.repository.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentSorterTest {
    private fun item(id: Long, title: String, created: Long, pages: Int, bytes: Long) =
        DocumentListItem(id, title, null, created, created, pages, bytes, false, null)

    private val items = listOf(
        item(1, "banana", 100, 2, 5_000),
        item(2, "Apple", 300, 9, 1_000),
        item(3, "cherry", 200, 5, 9_000)
    )

    @Test fun newestFirst() = assertEquals(listOf(2L, 3L, 1L), DocumentSorter.sort(items, SortOrder.NEWEST).map { it.docId })
    @Test fun oldestFirst() = assertEquals(listOf(1L, 3L, 2L), DocumentSorter.sort(items, SortOrder.OLDEST).map { it.docId })
    @Test fun titleIsCaseInsensitive() = assertEquals(listOf(2L, 1L, 3L), DocumentSorter.sort(items, SortOrder.TITLE).map { it.docId })
    @Test fun mostPages() = assertEquals(listOf(2L, 3L, 1L), DocumentSorter.sort(items, SortOrder.MOST_PAGES).map { it.docId })
    @Test fun largestSize() = assertEquals(listOf(3L, 1L, 2L), DocumentSorter.sort(items, SortOrder.LARGEST).map { it.docId })
    @Test fun emptyListStaysEmpty() = assertEquals(emptyList<DocumentListItem>(), DocumentSorter.sort(emptyList(), SortOrder.NEWEST))
}
