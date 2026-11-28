package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedPlacesTest {
    private var next = 0
    private val ids = { "id${next++}" }

    private fun place(name: String, lat: Double, lng: Double = 78.0) = Place(name, "$name street", Point(lat, lng))

    @Test
    fun newHomeReplacesOldHomeAndComesFirst() {
        var list = Saved.save(emptyList(), SavedKind.OTHER, "Gym", place("Gym", 17.0), ids)
        list = Saved.save(list, SavedKind.HOME, "Home", place("Flat", 17.1), ids)
        list = Saved.save(list, SavedKind.HOME, "Home", place("New flat", 17.2), ids)
        assertEquals(listOf(SavedKind.HOME, SavedKind.OTHER), list.map { it.kind })
        assertEquals("New flat", list[0].place.name)
    }

    @Test
    fun savingTheSamePlaceAgainRenamesIt() {
        var list = Saved.save(emptyList(), SavedKind.OTHER, "Cafe", place("Cafe", 17.0), ids)
        list = Saved.save(list, SavedKind.OTHER, "Coffee with Ravi", place("Cafe", 17.00005), ids)
        assertEquals(1, list.size)
        assertEquals("Coffee with Ravi", list[0].label)
    }

    @Test
    fun blankLabelFallsBackToThePlaceNameAndLongLabelsAreCut() {
        val list = Saved.save(emptyList(), SavedKind.OTHER, "  ", place("Charminar", 17.36), ids)
        assertEquals("Charminar", list[0].label)
        val long = Saved.rename(list, list[0].id, "x".repeat(60))
        assertEquals(Saved.MAX_LABEL, long[0].label.length)
    }

    @Test
    fun homeAndWorkCannotBeRenamed() {
        val list = Saved.save(emptyList(), SavedKind.WORK, "Work", place("Office", 17.4), ids)
        assertEquals("Work", Saved.rename(list, list[0].id, "Office")[0].label)
    }

    @Test
    fun placesWithoutALocationAreNotSaved() {
        assertEquals(emptyList<SavedPlace>(), Saved.save(emptyList(), SavedKind.HOME, "Home", Place("x", null, null, "pid"), ids))
    }

    @Test
    fun findsTheSavedPlaceAtAPoint() {
        val list = Saved.save(emptyList(), SavedKind.HOME, "Home", place("Flat", 17.1), ids)
        assertEquals("Home", Saved.at(list, Point(17.10001, 78.0))?.label)
        assertNull(Saved.at(list, Point(17.2, 78.0)))
    }

    @Test
    fun roundTripsThroughJson() {
        var list = Saved.save(emptyList(), SavedKind.HOME, "Home", place("Flat", 17.1), ids)
        list = Saved.save(list, SavedKind.OTHER, "Gym", place("Gym", 17.3), ids)
        assertEquals(list, Saved.fromJson(Saved.toJson(list)))
        assertEquals(emptyList<SavedPlace>(), Saved.fromJson("not json"))
    }
}
