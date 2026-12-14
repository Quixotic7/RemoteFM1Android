// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// (iOS 5c1c5ee, 498b969, 697050c) the Firmware page's search box: a name typed, only the matching tiles; no match
// says so; the clear button brings them all back.
package com.quixotic7.remotefm1.firmware

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quixotic7.remotefm1.MainActivity
import com.quixotic7.remotefm1.ui.SheetPageId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirmwareSearchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    // (the app animates all the time: the clock by hand, as RecompositionTest)
    @Before fun manualClock() { rule.mainClock.autoAdvance = false }

    private fun tick() = repeat(20) { rule.mainClock.advanceTimeBy(16) }

    /** somewhere in the page's lazy list (only what is on the screen exists) */
    private fun listed(tag: String): Boolean {
        val l = rule.activity.appUi.firmwareList
        fun go(i: Int) { rule.runOnUiThread { l.requestScrollToItem(i) }; tick() }
        val found = (0 until l.layoutInfo.totalItemsCount).any { go(it); rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        go(0)
        return found
    }

    @Test fun searchShowsOnlyTheMatchingTiles() {
        val a = rule.activity.appUi
        rule.runOnUiThread {
            a.listPrefs.hideBuiltIn(false)
            a.listPrefs.query = ""
            a.openSheet(SheetPageId.FIRMWARE)
        }
        tick()
        try {
            rule.onNodeWithTag("tile-fw-choralroot").assertExists()
            rule.onNodeWithTag("tile-fw-felucca").assertExists()
            assertTrue(listed("get-more"))

            rule.onNodeWithTag("firmware-search").performTextInput("FELUC")
            tick()
            rule.onNodeWithTag("tile-fw-felucca").assertExists()
            rule.onNodeWithTag("tile-fw-choralroot").assertDoesNotExist()
            assertFalse(listed("get-more"))     // (a search that finds something: the results first)

            rule.onNodeWithTag("firmware-search-clear").performSemanticsAction(SemanticsActions.OnClick)
            tick()
            rule.onNodeWithTag("firmware-search").performTextInput("zzqx")
            tick()
            rule.onNodeWithText("No firmware matches", substring = true).assertExists()
            rule.onNodeWithTag("tile-fw-felucca").assertDoesNotExist()
            assertTrue(listed("get-more"))

            rule.onNodeWithTag("firmware-search-clear").performSemanticsAction(SemanticsActions.OnClick)
            tick()
            rule.onNodeWithTag("tile-fw-choralroot").assertExists()

            // the Built in toggle hides them (Get firmware stays, after the imported ones)
            rule.onNodeWithTag("toggle-builtin").performSemanticsAction(SemanticsActions.OnClick)
            tick()
            rule.onNodeWithTag("tile-fw-choralroot").assertDoesNotExist()
            assertTrue(listed("get-more"))
        } finally {
            rule.runOnUiThread {
                a.listPrefs.hideBuiltIn(false)
                a.listPrefs.query = ""
            }
        }
    }
}
