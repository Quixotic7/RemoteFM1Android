// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Clean up old versions (iOS 499d9b3) on the real model: the old version playing is replaced by the newest, its file
// goes, the memory and the named states stay, a safety copy is kept.
package com.quixotic7.remotefm1.firmware

import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.FlashFile
import com.quixotic7.remotefm1.MainActivity
import com.quixotic7.remotefm1.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CleanUpTest {
    @get:Rule val rule = ActivityScenarioRule(MainActivity::class.java)

    private fun <T> ui(f: () -> T): T {
        var r: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { r = runCatching(f) }
        return r!!.getOrThrow()
    }

    @Test fun thePlayingOldVersionGivesWayToTheNewest() {
        val m = ui { AppModel.peek()!! }
        val lib = m.fw.library
        val was = m.selected
        val mine = ArrayList<ImportedFirmware>()
        try {
            val amb = FirmwareTestFiles.amb(InstrumentationRegistry.getInstrumentation().targetContext).readBytes()
            // (the same file as version 1.2: in its manifest and in its descriptor's string)
            val old = amb.copyOf()
            val text = String(amb, Charsets.ISO_8859_1)
            for (r in listOf(Regex("\"version\"\\s*:\\s*\"1\\.3"), Regex("AMB-1 1\\.3(?=\u0000)"))) {
                for (f in r.findAll(text)) old[f.range.last] = '2'.code.toByte()
            }
            mine += lib.import(old.inputStream(), "amb-1.2.rfm1")
            mine += lib.import(amb.inputStream(), "amb-1.3.rfm1")
            assertNull(mine[0].error)
            assertEquals("1.2", mine[0].version)
            ui { m.refreshCatalog(); m.select(mine[0].key); if (m.mode != Mode.CORE) m.useMode(Mode.CORE) }
            Thread.sleep(1500)
            ui { m.saveState("clean up test", null) }
            Thread.sleep(1500)
            val states = m.safety.states(mine[0].key)
            assertTrue(states.any { it.name == "clean up test" })
            val newest = lib.replaced(m.catalog).first { it.first.key == mine[0].key }.second
            assertTrue(newest.id != mine[0].key)
            ui { m.cleanUpOldVersions() }
            val end = System.currentTimeMillis() + 30_000
            while (m.cleaning && System.currentTimeMillis() < end) Thread.sleep(50)
            ui {}
            assertEquals("the newest plays", newest.id, m.selected)
            assertEquals(Mode.CORE, m.mode)
            assertEquals(0, m.oldVersions)
            assertNull(lib.entry(mine[0].key))
            assertTrue(lib.entry(newest.id) != null)
            assertEquals("the named states stay", states.map { it.id }, m.safety.states(newest.id).map { it.id })
            assertTrue("the memory stays", FlashFile.read(m.fw.flashFile(newest.id), 0).data != null)
            assertTrue("a safety copy", m.safety.safetyCopies(newest.id).any { it.reason.startsWith("before deleting") || it.reason.startsWith("before update") })
        } finally {
            ui { m.select(was) }
            mine.forEach { f -> lib.entry(f.key)?.let { lib.delete(it) } }
            m.stateLib.list("amb").filter { it.name == "clean up test" }.forEach { m.stateLib.delete(it) }
            ui { m.refreshCatalog() }
        }
    }

    /** (iOS f2e78f5) the real Felucca, built in: it starts from its download's memory, written later; Reset drops both */
    @Test fun aBuiltInFirmwareGoesOnFromItsDownload() {
        val m = ui { AppModel.peek()!! }
        val was = m.selected
        val own = m.fw.flashFile("felucca")
        val other = java.io.File(m.fw.flashDir, "rfm1-felucca.bin")
        ui { m.select("choralroot"); if (m.mode != Mode.CORE) m.useMode(Mode.CORE) }
        m.flash.flush()
        val kept = listOf(own, other).flatMap { listOf(it, FlashFile.prevFile(it), FlashFile.metaFile(it)) }
            .associateWith { if (it.isFile) it.readBytes() else null }
        try {
            ui { m.select("felucca") }
            ui { m.select("choralroot") }                          // (its last save queued: on disk before it is compared)
            m.flash.flush()
            val played = FlashFile.read(own, 0).data!!.copyOf().also { it[it.size - 1] = 0x5A }
            FlashFile.write(played, other, "felucca", m.fw.core("felucca")!!.version, now = System.currentTimeMillis() / 1000.0 + 1)
            ui { m.select("felucca") }
            assertEquals("felucca", m.selected)
            assertTrue("the download's memory", FlashFile.read(own, 0).data!!.contentEquals(played))
            ui { m.resetFlash() }
            assertTrue("gone with a reset", !other.exists())
            assertTrue(m.safety.safetyCopies("felucca").any { it.sha256 == FlashFile.sha256(played) })
        } finally {
            ui { m.select("choralroot") }
            m.flash.flush()
            kept.forEach { (f, d) -> if (d != null) f.writeBytes(d) else f.delete() }
            ui { m.select(was) }
        }
    }
}
