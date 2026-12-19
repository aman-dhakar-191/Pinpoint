package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SaveAndFindTest {
    private var next = 0
    private val ids = { "id${next++}" }

    private fun place(name: String, lat: Double) = Place(name, null, Point(lat, 78.0))

    @Test
    fun newPlaceComesBackWithItsId() {
        val r = Saved.saveAndFind(emptyList(), SavedKind.OTHER, "Cinema", place("PVR", 17.0), ids)
        assertEquals("id0", r.saved!!.id)
        assertEquals("Cinema", r.saved!!.label)
        assertNull(r.replaced)
    }

    @Test
    fun newWorkSaysWhichWorkItReplaced() {
        val first = Saved.saveAndFind(emptyList(), SavedKind.WORK, "Work", place("Old office", 17.0), ids)
        val r = Saved.saveAndFind(first.list, SavedKind.WORK, "Work", place("Smartworks", 17.4), ids)
        assertEquals("Old office", r.replaced!!.place.name)
        assertEquals(1, r.list.size)
        assertEquals("Smartworks", r.saved!!.place.name)
    }

    @Test
    fun savingTheSameWorkAgainReplacesNothing() {
        val first = Saved.saveAndFind(emptyList(), SavedKind.WORK, "Work", place("Office", 17.0), ids)
        val r = Saved.saveAndFind(first.list, SavedKind.WORK, "Work", place("Office", 17.00001), ids)
        assertNull(r.replaced)
    }

    @Test
    fun sameSpotAgainUnderOtherKeepsItsIdAndRenames() {
        val first = Saved.saveAndFind(emptyList(), SavedKind.OTHER, "Cafe", place("Cafe", 17.0), ids)
        val r = Saved.saveAndFind(first.list, SavedKind.OTHER, "Coffee", place("Cafe", 17.00005), ids)
        assertEquals(first.saved!!.id, r.saved!!.id)
        assertEquals("Coffee", r.saved!!.label)
        assertEquals(1, r.list.size)
    }

    @Test
    fun savedOtherMovesToWork() {
        val first = Saved.saveAndFind(emptyList(), SavedKind.OTHER, "Smartworks", place("Smartworks", 17.4), ids)
        val r = Saved.saveAndFind(first.list, SavedKind.WORK, "Smartworks", place("Smartworks", 17.4), ids)
        assertEquals(listOf(SavedKind.WORK), r.list.map { it.kind })
        assertEquals(SavedKind.WORK, r.saved!!.kind)
    }
}
