package com.pdfallrounder.app.data.local.referrer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the pure ad-source marker predicate (FR-009). */
class InstallReferrerAdSourceDetectorTest {

    @Test
    fun `detects google ads click id`() {
        assertTrue(isAdSourcedReferrer("utm_source=adwords&utm_medium=cpc&gclid=CjwKCAiA"))
    }

    @Test
    fun `detects utm source tag`() {
        assertTrue(isAdSourcedReferrer("utm_source=facebook&utm_campaign=launch"))
    }

    @Test
    fun `detects ad network marker`() {
        assertTrue(isAdSourcedReferrer("utm_source=admob"))
    }

    @Test
    fun `detects tapjoy marker`() {
        assertTrue(isAdSourcedReferrer("utm_source=tapjoy&offer=install"))
    }

    @Test
    fun `markers match case-insensitively`() {
        assertTrue(isAdSourcedReferrer("utm_source=AdWords"))
    }

    @Test
    fun `clean install referrer is not ad sourced`() {
        assertFalse(isAdSourcedReferrer("utm_source=organic&utm_medium=play_store"))
    }

    @Test
    fun `empty and null-like referrers are not ad sourced`() {
        assertFalse(isAdSourcedReferrer(""))
        assertFalse(isAdSourcedReferrer("   "))
    }

    @Test
    fun `referrer without any marker is not ad sourced`() {
        assertFalse(isAdSourcedReferrer("friend_referral&code=ABC123"))
    }
}
