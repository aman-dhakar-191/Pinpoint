package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrImageTest {
    @Test
    fun encodesTheJoinLink() {
        val bits = checkNotNull(QrImage.matrix(ShareCode.link("2345678ABC")))
        assertEquals(bits.width, bits.height)
        // At least version 1 (21 modules) plus the one-module margin on each side.
        assertTrue(bits.width >= 23)
    }

    @Test
    fun linkRoundTripsThroughNormalize() {
        assertEquals("2345678ABC", ShareCode.normalize(ShareCode.link("2345678ABC")))
    }
}
