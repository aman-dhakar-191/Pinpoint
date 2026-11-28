package io.github.amandhakar.pinpoint.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationAccessTest {
    @Test
    fun accessFollowsTheGrantedPermissions() {
        assertEquals(LocationAccess.PRECISE, locationAccess(fineGranted = true, coarseGranted = true))
        assertEquals(LocationAccess.APPROXIMATE, locationAccess(fineGranted = false, coarseGranted = true))
        assertEquals(LocationAccess.NONE, locationAccess(fineGranted = false, coarseGranted = false))
    }

    @Test
    fun firstRequestShowsTheDialog() {
        assertFalse(mustUseSettings(LocationAccess.NONE, askedBefore = false, showRationale = false))
    }

    @Test
    fun afterOneNoTheDialogCanStillShow() {
        assertFalse(mustUseSettings(LocationAccess.NONE, askedBefore = true, showRationale = true))
    }

    @Test
    fun afterTwoNosOnlySettingsHelps() {
        assertTrue(mustUseSettings(LocationAccess.NONE, askedBefore = true, showRationale = false))
        assertTrue(mustUseSettings(LocationAccess.APPROXIMATE, askedBefore = true, showRationale = false))
    }

    @Test
    fun preciseNeverNeedsSettings() {
        assertFalse(mustUseSettings(LocationAccess.PRECISE, askedBefore = true, showRationale = false))
    }

    @Test
    fun coordinatesUseFiveDecimals() {
        assertEquals("28.61394, 77.20902", formatLatLng(28.613939, 77.209021))
        assertEquals("-33.86882, 151.20930", formatLatLng(-33.868820, 151.209296))
    }
}
