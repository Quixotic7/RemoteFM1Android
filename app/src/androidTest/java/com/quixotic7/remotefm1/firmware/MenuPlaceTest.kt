// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// (testers and the owner, 2026-12-14) the two firmware lists stay where they were, with their search: back from a
// firmware's page (also when the list changed meanwhile), and the sheet closed and opened again from the firmware's
// name. A firmware picked opens its own page, back to the list; the system's back goes where the back row does.
// Controls has the Firmware row first, and pulling the sheet down opens the page it was closed on.
package com.quixotic7.remotefm1.firmware

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quixotic7.remotefm1.MainActivity
import com.quixotic7.remotefm1.ui.SheetPageId
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class MenuPlaceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    // (the app animates all the time: the clock by hand, as FirmwareSearchTest)
    @Before fun manualClock() { rule.mainClock.autoAdvance = false }

    private fun tick() = repeat(40) { rule.mainClock.advanceTimeBy(16) }
    private fun top(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y
    private fun click(tag: String) { rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick); tick() }
    private fun systemBack() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; tick() }

    private fun reopen(a: com.quixotic7.remotefm1.ui.AppUi) {
        rule.runOnUiThread { a.closeSheet() }
        tick()
        rule.onNodeWithTag("sheet").assertDoesNotExist()
        rule.runOnUiThread { a.openFirmwareList() }                // (what the status row's firmware name does)
        tick()
    }

    private fun at(l: LazyListState) = l.firstVisibleItemIndex to l.firstVisibleItemScrollOffset

    private fun fakes(n: IntRange) = n.map { AvailableFirmware("fake$it", name = "Fake $it", version = "1.0") }

    @Suppress("UNCHECKED_CAST")
    private fun list(store: FirmwareStore) = FirmwareStore::class.java.getDeclaredField("_available")
        .apply { isAccessible = true }.get(store) as MutableStateFlow<List<AvailableFirmware>>

    @Test fun backKeepsThePlaceAndTheSearch() {
        val a = rule.activity.appUi
        val store = a.model.fw.store
        // (no check of the real catalog while the test's list is in)
        FirmwareStore::class.java.getDeclaredField("attempted").apply { isAccessible = true }.set(store, Instant.now())
        Thread.sleep(500)
        val end = System.currentTimeMillis() + 60_000              // (the launch's own check, when it was running)
        while (store.checking.value && System.currentTimeMillis() < end) Thread.sleep(100)
        val list = list(store)
        val real = list.value
        val filter = a.listPrefs.filter
        try {
            rule.runOnUiThread {
                list.value = fakes(100..199)
                a.listPrefs.filter("all")
                a.listPrefs.query = ""
                a.listPrefs.catalogQuery = ""
                a.openSheet(SheetPageId.FIRMWARE)
            }
            tick()
            rule.runOnUiThread { a.firmwareList.dispatchRawDelta(300f) }
            tick()
            val page = at(a.firmwareList)
            assertTrue("the Firmware page scrolls", page != 0 to 0)

            click("get-more")
            rule.onNodeWithTag("catalog-search").performTextInput("fake")
            tick()
            rule.onNodeWithTag("catalog-search").performSemanticsAction(SemanticsActions.OnImeAction)
            tick()
            for (viaSystem in listOf(false, true)) {
                // (a lazy list: its first rows are the buttons, the search and the title)
                rule.runOnUiThread { a.catalogList.requestScrollToItem(3 + a.model.fw.store.available.value.indexOfFirst { it.id == "fake160" }, -300) }
                tick()
                rule.onNodeWithTag("catalog-fake160").assertIsDisplayed()
                val at = top("catalog-fake160")
                click("catalog-fake160")
                rule.onNodeWithTag("catalog-fake160").assertDoesNotExist()
                if (viaSystem) {                                // (a check brings three more above it)
                    rule.runOnUiThread { list.value = fakes(97..199) }
                    tick()
                    systemBack()
                } else click("sheet-back")
                assertEquals("back at the same place (system back: $viaSystem)", at, top("catalog-fake160"), 1f)
                assertEquals("fake", a.listPrefs.catalogQuery)
            }

            // closed and opened again: Get firmware, the list last shown, where it was
            val at = top("catalog-fake160")
            reopen(a)
            assertEquals(SheetPageId.GET_FIRMWARE, a.page)
            assertEquals("Get firmware where it was", at, top("catalog-fake160"), 1f)
            assertEquals("fake", a.listPrefs.catalogQuery)

            // a firmware played from there: its page, then back to the list
            click("catalog-fake160")
            rule.runOnUiThread { a.openPlaying(SheetPageId.GET_FIRMWARE) }
            tick()
            rule.onNodeWithTag("catalog-fake160").assertDoesNotExist()
            systemBack()
            assertEquals("back from the played firmware", at, top("catalog-fake160"), 1f)

            systemBack()
            assertEquals(SheetPageId.FIRMWARE, a.page)
            assertEquals("the Firmware page where it was", page, at(a.firmwareList))
        } finally {
            rule.runOnUiThread { list.value = real; a.listPrefs.catalogQuery = ""; a.listPrefs.filter(filter); a.closeSheet() }
        }
    }

    @Test fun aPickedFirmwareGoesBackToTheListWhereItWas() {
        val a = rule.activity.appUi
        val was = a.model.selected
        try {
            rule.runOnUiThread {
                a.listPrefs.hideBuiltIn(false)
                a.listPrefs.query = ""
                a.openSheet(SheetPageId.FIRMWARE)
            }
            tick()
            rule.runOnUiThread { a.firmwareList.dispatchRawDelta(250f) }
            tick()
            val at = at(a.firmwareList)
            assertTrue("the list scrolls", at != 0 to 0)
            for (viaSystem in listOf(false, true)) {
                val id = if (viaSystem) "choralroot" else "felucca"
                click("tile-fw-$id")
                assertEquals(id, a.model.selected)
                assertEquals(SheetPageId.PLAYING, a.page)
                rule.onNodeWithTag("sheet-title", useUnmergedTree = true).assertTextEquals(a.current!!.name)
                // (its States and back: its own page again)
                click("row-states")
                if (viaSystem) systemBack() else click("sheet-back")
                assertEquals(SheetPageId.PLAYING, a.page)
                if (viaSystem) systemBack() else click("sheet-back")
                assertEquals(SheetPageId.FIRMWARE, a.page)
                rule.onNodeWithTag("sheet-title", useUnmergedTree = true).assertTextEquals("Firmware")
                assertEquals("the list where it was (system back: $viaSystem)", at, at(a.firmwareList))
            }
            // closed on the firmware's page, opened again: the list, not the page
            click("tile-fw-felucca")
            reopen(a)
            assertEquals(SheetPageId.FIRMWARE, a.page)
            assertEquals("opened again where it was", at, at(a.firmwareList))
            systemBack()
            assertEquals("Controls", null, a.page)
            assertTrue(a.ui.sheetOpen)
        } finally {
            rule.runOnUiThread { a.model.select(was); a.closeSheet() }
        }
    }

    @Test fun controlsHasTheFirmwareRowFirst() {
        val a = rule.activity.appUi
        rule.runOnUiThread { a.openSheet() }
        tick()
        rule.onNodeWithTag("row-firmware").assertIsDisplayed()
        assertTrue(top("row-firmware") < top("row-savestate"))
        assertTrue(top("row-savestate") < top("row-midi"))
        click("row-firmware")
        assertEquals(SheetPageId.FIRMWARE, a.page)
        rule.runOnUiThread { a.closeSheet() }
    }

    /** (the owner, 2026-12-14) pulled down: the page it was closed on, scrolled as it was; not where the firmware's
     *  name led; a page opened from the one above starts at its top */
    @Test fun pulledDownOpensWhereItWasClosed() {
        val a = rule.activity.appUi
        fun pullDown() { rule.runOnUiThread { a.pullDown() }; tick() }
        fun close() { rule.runOnUiThread { a.closeSheet() }; tick(); rule.onNodeWithTag("sheet").assertDoesNotExist() }
        fun scroll(p: SheetPageId?): Int { rule.runOnUiThread { a.scrollOf(p).dispatchRawDelta(200f) }; tick(); return a.scrollOf(p).value }
        pullDown()
        assertEquals("the first time: Controls", null, a.page)
        val controls = scroll(null)
        assertTrue(controls > 0)
        click("row-midi")
        val midi = scroll(SheetPageId.MIDI)
        assertTrue(midi > 0)
        close()
        pullDown()
        assertEquals(SheetPageId.MIDI, a.page)
        assertEquals(midi, a.scrollOf(SheetPageId.MIDI).value)
        close()
        // the firmware's name in between: its list, and Controls still where it was
        rule.runOnUiThread { a.openFirmwareList() }
        tick()
        assertEquals(SheetPageId.FIRMWARE, a.page)
        close()
        pullDown()
        assertEquals(SheetPageId.MIDI, a.page)
        assertEquals(midi, a.scrollOf(SheetPageId.MIDI).value)
        click("sheet-back")
        assertEquals("Controls where it was", controls, a.scrollOf(null).value)
        click("row-midi")
        assertEquals("from its top", 0, a.scrollOf(SheetPageId.MIDI).value)
        click("sheet-back")
        // closed on Controls: Controls
        close()
        pullDown()
        assertEquals(null, a.page)
        assertEquals(controls, a.scrollOf(null).value)
        // a file from another device isn't opened again
        rule.runOnUiThread { a.openSheet(SheetPageId.TRANSFER) }
        tick()
        close()
        pullDown()
        assertEquals(null, a.page)
        close()
    }
}
