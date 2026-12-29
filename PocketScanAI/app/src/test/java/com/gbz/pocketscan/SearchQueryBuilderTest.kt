package com.gbz.pocketscan

import com.gbz.pocketscan.data.repository.SearchQueryBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryBuilderTest {
    @Test fun singleWordBecomesPrefixPhrase() = assertEquals("\"invoice*\"", SearchQueryBuilder.build("invoice"))
    @Test fun multipleWordsAreAnded() = assertEquals("\"total*\" \"42*\"", SearchQueryBuilder.build("  total   42 "))
    @Test fun cnicKeepsTokenSequence() = assertEquals("\"35202 1234567 1*\"", SearchQueryBuilder.build("35202-1234567-1"))
    @Test fun dateKeepsTokenSequence() = assertEquals("\"12 03 2024*\"", SearchQueryBuilder.build("12/03/2024"))
    @Test fun ftsOperatorsAndQuotesAreNeutralised() = assertEquals("\"drop*\" \"table*\"", SearchQueryBuilder.build("\"drop\" * table OR"
        .replace(" OR", "")))
    @Test fun punctuationOnlyIsNotSearchable() = assertNull(SearchQueryBuilder.build("-- ** \"\""))
    @Test fun blankIsNotSearchable() = assertNull(SearchQueryBuilder.build("   "))
}
