package com.gbz.pocketscan.data.repository

import com.gbz.pocketscan.data.local.DocumentListItem

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    TITLE("Title A–Z"),
    MOST_PAGES("Most pages"),
    LARGEST("Largest size")
}

object DocumentSorter {
    fun sort(items: List<DocumentListItem>, order: SortOrder): List<DocumentListItem> = when (order) {
        SortOrder.NEWEST -> items.sortedByDescending { it.createdAt }
        SortOrder.OLDEST -> items.sortedBy { it.createdAt }
        SortOrder.TITLE -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        SortOrder.MOST_PAGES -> items.sortedWith(
            compareByDescending<DocumentListItem> { it.pageCount }.thenByDescending { it.createdAt }
        )
        SortOrder.LARGEST -> items.sortedWith(
            compareByDescending<DocumentListItem> { it.totalBytes }.thenByDescending { it.createdAt }
        )
    }
}

/** Turns free user input into a safe FTS4 MATCH expression. */
object SearchQueryBuilder {
    /**
     * Every whitespace separated term becomes a (prefix) phrase of its alphanumeric parts, all terms are ANDed.
     * "12345-1234567-1" -> "12345 1234567 1*"  which matches the unicode61 tokenisation of the stored text.
     * Returns null when the input contains nothing searchable.
     */
    fun build(input: String): String? {
        val terms = input.trim().split(Regex("\\s+"))
            .map { term -> term.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim() }
            .filter { it.isNotEmpty() }
            .map { cleaned -> "\"" + cleaned.replace(Regex("\\s+"), " ") + "*\"" } // FTS4 prefix star must be INSIDE the quotes
        return if (terms.isEmpty()) null else terms.joinToString(" ")
    }
}

/** Folder-name validation shared by the UI and the repository. */
object FolderRules {
    const val MAX_LENGTH = 32

    /** Returns an error message or null if [name] is acceptable. */
    fun validate(name: String, existing: List<String>, ignore: String? = null): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Folder name cannot be empty"
        if (trimmed.length > MAX_LENGTH) return "Folder name is too long"
        if (trimmed.equals("All", ignoreCase = true)) return "That name is reserved"
        val clash = existing.any { it.equals(trimmed, ignoreCase = true) && !it.equals(ignore, ignoreCase = true) }
        return if (clash) "A folder with this name already exists" else null
    }
}
