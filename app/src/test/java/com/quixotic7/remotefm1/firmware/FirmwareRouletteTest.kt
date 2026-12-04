// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Firmware roulette's pick logic (FirmwareRoulette.kt) against RemoteFM1 a705aa7 web/site/test.mjs's "roulette:"
// checks, plus the app's two pools (one per firmware id, the installed copy first) and the kept recent list.
package com.quixotic7.remotefm1.firmware

import com.quixotic7.remotefm1.firmware.FirmwareRoulette.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareRouletteTest {
    private val items = (0 until 30).map {
        Item("f$it", "F$it", fav = it < 3, categories = listOf(if (it % 2 == 1) "Synth" else "Drums"), fantasy = it == 4)
    }

    @Test fun chipsNarrowThePool() {
        val drums = FirmwareRoulette.narrow(items, cat = "Drums")
        assertTrue(drums.all { "Drums" in it.categories })
        assertEquals(15, drums.size)
        assertEquals("f0,f1,f2", FirmwareRoulette.narrow(items, fav = true).joinToString(",") { it.key })
        assertEquals("f4", FirmwareRoulette.narrow(items, cat = "Fantasy CFW").joinToString(",") { it.key })
    }

    @Test fun needsAudioInputIsLeftOut() {
        val r = FirmwareRoulette.runnable(listOf(Item("a", "A", ain = "needs"), Item("b", "B", ain = "wants"), Item("c", "C")))
        assertEquals("b,c", r.joinToString(",") { it.key })
    }

    @Test fun emptyDownloadedSpinsTheCatalog() {
        assertEquals("cat", FirmwareRoulette.modeNow("down", 0))
        assertEquals("down", FirmwareRoulette.modeNow("down", 2))
        assertEquals("cat", FirmwareRoulette.modeNow("cat", 5))
    }

    @Test fun noRepeatsIn200Spins() {
        var recent = emptyList<String>()
        var repeats = 0
        var playing = 0
        for (n in 0 until 200) {
            var seed = (n * 7919 + 13) % 1000
            val f = FirmwareRoulette.pick(items, "f$playing", recent) { seed = (seed * 9301 + 49297) % 233280; seed / 233280.0 }!!
            if (f.key == "f$playing" || f.key in recent.takeLast(FirmwareRoulette.RECENT)) repeats++
            recent = FirmwareRoulette.remember(recent, f.key)
            playing = f.key.drop(1).toInt()
        }
        assertEquals(0, repeats)
        assertEquals(FirmwareRoulette.RECENT, recent.size)
    }

    @Test fun smallPoolStillGivesOne() {
        val two = items.take(2)
        assertEquals("f1", FirmwareRoulette.pick(two, "f0", listOf("f1"))?.key)
        assertNull(FirmwareRoulette.pick(two.take(1), "f0"))
        assertNull(FirmwareRoulette.pick(emptyList()))
    }

    @Test fun theNewest20AreHeldBack() {
        val spun = items.take(29).map { it.key }
        assertEquals("f0", FirmwareRoulette.pick(items, recent = spun) { 0.0 }?.key)
        assertEquals("f29", FirmwareRoulette.pick(items, recent = spun) { 0.99 }?.key)
    }

    @Test fun poolsOnePerIdInstalledFirst() {
        val here = listOf(Item("amb", "AMB-1", selectId = "imported:abc"), Item("choralroot", "ChoralRoot", selectId = "choralroot"))
        val cat = listOf(Item("amb", "AMB-1", available = AvailableFirmware("amb")), Item("abyss", "ABYSS", available = AvailableFirmware("abyss")))
        val p = FirmwareRoulette.pools(here, cat)
        assertEquals("amb,choralroot", p.down.joinToString(",") { it.key })
        assertEquals("amb,choralroot,abyss", p.cat.joinToString(",") { it.key })
        assertTrue(p.cat.first().installed)
    }

    @Test fun recentKeptAsAStringList() {
        val r = listOf("a", "b", "c")
        assertEquals(r, FirmwareRoulette.decodeRecent(FirmwareRoulette.encodeRecent(r)))
        assertEquals(emptyList<String>(), FirmwareRoulette.decodeRecent(null))
        assertEquals(emptyList<String>(), FirmwareRoulette.decodeRecent("not json"))
        assertEquals(listOf("b", "c", "a"), FirmwareRoulette.remember(r, "a"))
    }
}
