package com.locstudio.autoreup

import com.locstudio.autoreup.update.VersionComparator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun `detects newer semantic versions including multi-digit patch`() {
        assertTrue(VersionComparator.isNewerVersion("v1.0.10", "1.0.2"))
        assertTrue(VersionComparator.isNewerVersion("v1.1.0", "1.0.99"))
        assertFalse(VersionComparator.isNewerVersion("v1.0.2", "1.0.2"))
        assertFalse(VersionComparator.isNewerVersion("v1.0.1", "1.0.2"))
    }
}
