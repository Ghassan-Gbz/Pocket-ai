package com.gbz.pocketscan

import com.gbz.pocketscan.data.repository.FolderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FolderRulesTest {
    private val existing = listOf("Receipts", "Work")

    @Test fun acceptsNewName() = assertNull(FolderRules.validate("Travel", existing))
    @Test fun rejectsBlank() = assertNotNull(FolderRules.validate("   ", existing))
    @Test fun rejectsDuplicateIgnoringCase() = assertNotNull(FolderRules.validate("receipts", existing))
    @Test fun allowsRenamingToOwnName() = assertNull(FolderRules.validate("Work", existing, ignore = "Work"))
    @Test fun rejectsReservedAll() = assertNotNull(FolderRules.validate("all", existing))
    @Test fun rejectsTooLong() = assertNotNull(FolderRules.validate("x".repeat(FolderRules.MAX_LENGTH + 1), existing))
    @Test fun trimsBeforeChecking() = assertEquals("A folder with this name already exists", FolderRules.validate("  Work ", existing))
}
