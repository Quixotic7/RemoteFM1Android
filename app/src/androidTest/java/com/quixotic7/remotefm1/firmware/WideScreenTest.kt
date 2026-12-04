// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Wide screens ("fb1", remotefm1format 67c42be docs/CAPABILITIES.md "Wide screens (fb1)") in the engine, as the
// website's engines/rfm1/fb-test.mjs (RemoteFM1 b6a3d6c) checks them: the manifest's "screens" (bad entries skipped,
// at most 8, [240, 240] added; none given: the record's max), the record read through a fresh rfm1_fb() on every read
// (the test cart fills it only inside that call, as Felucca Unleashed 0.39 does), each size asked and drawn, a size not
// offered refused, 240 x 240 while a mirror takes the screen (and a wide frame squared, centred on black, for whatever
// takes 240 x 240), the size asked again after a power cycle, and a firmware without fb1 exactly as before.
// The cart: the test APK's assets/fb/fb_cart.wasm (fb_cart.c, the website's fixture, built by scripts/build_fb_cart.sh)
// with a manifest added per case.
package com.quixotic7.remotefm1.firmware

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.quixotic7.remotefm1.RfmEngine
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class WideScreenTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val assets = InstrumentationRegistry.getInstrumentation().context.assets
    private lateinit var root: File
    private val r = JSONObject()
    private var name = ""

    private val cart by lazy { assets.open("fb/fb_cart.wasm").use { it.readBytes() } }
    private val man: Map<String, Any> = mapOf("rfm1" to 1, "abi" to 6, "id" to "fbtest", "name" to "Wide Screen Test",
        "version" to "1.0", "license" to "GPL-3.0-only", "source_url" to "https://github.com/Quixotic7/RemoteFM1@0",
        "virtual" to true, "wants" to JSONArray(listOf("fb1")))
    /** the website's test sizes (build_fb.sh) */
    private val sizes = listOf(intArrayOf(480, 272), intArrayOf(400, 240), intArrayOf(320, 240), intArrayOf(240, 240))

    @Before fun setUp() { root = File(ctx.cacheDir, "fb-${System.nanoTime()}").also { it.mkdirs() } }
    @After fun tearDown() {
        root.deleteRecursively()
        FirmwareTest.save(name, r)
    }

    private fun file(m: Map<String, Any>): String {
        val js = JSONObject(m).toString().toByteArray()
        val f = File(root, "fb-${System.nanoTime()}.rfm1")
        f.writeBytes(cart + WasmBytes.custom("rfm1", js))
        return f.path
    }

    private fun screens(m: Map<String, Any>): List<List<Int>> = WasmCoreUnderTest(file(m)).use { c ->
        c.boot()
        c.run(50)
        c.e.screens().map { it.toList() }
    }

    private val buf: ByteBuffer = ByteBuffer.allocateDirect(480 * 320 * 4).order(ByteOrder.nativeOrder())
    private val size = IntArray(2)

    /** the frame at its own size: (w, h, rgba) */
    private fun frame(e: RfmEngine): Triple<Int, Int, ByteArray> {
        buf.rewind()
        e.previewWide(0, buf, size)
        val out = ByteArray(size[0] * size[1] * 4)
        buf.rewind()
        buf.get(out)
        return Triple(size[0], size[1], out)
    }

    private fun px(f: Triple<Int, Int, ByteArray>, x: Int, y: Int): Int {
        val o = (y * f.first + x) * 4
        val b = f.third
        return (b[o].toInt() and 0xFF) shl 16 or ((b[o + 1].toInt() and 0xFF) shl 8) or (b[o + 2].toInt() and 0xFF)
    }

    /** the test cart's picture at w x h: the corners, the frame, one bar per 40 pixels across the middle */
    private fun checkPicture(f: Triple<Int, Int, ByteArray>, w: Int, h: Int, what: String) {
        assertEquals("$what: width", w, f.first)
        assertEquals("$what: height", h, f.second)
        assertEquals("$what: red top left", RED, px(f, 5, 5))
        assertEquals("$what: green top right", GREEN, px(f, w - 6, 5))
        assertEquals("$what: blue bottom left", BLUE, px(f, 5, h - 6))
        assertEquals("$what: yellow bottom right", YELLOW, px(f, w - 6, h - 6))
        assertEquals("$what: the white frame", WHITE, px(f, 1, h / 3))
        assertEquals("$what: the background", BG, px(f, 30, h / 3))
        var bars = 0
        var on = false
        for (x in 0 until w) {
            val o = px(f, x, h / 2) == ORANGE
            if (o && !on) bars++
            on = o
        }
        assertEquals("$what: bars", w / 40, bars)
    }

    @Test fun manifestScreens() {
        name = "fb_manifest_screens"
        // bad entries skipped, only the first 8 looked at, [240, 240] added
        val messy = JSONArray("""[[480,272],[500,240],[240,300],[300,320],[240,200],[480,272],"x",[320.5,240],[400,240],[320,240]]""")
        assertEquals(listOf(listOf(480, 272), listOf(240, 240)), screens(man + ("screens" to messy)))
        // in order, best first, [240, 240] where the manifest put it
        assertEquals(listOf(listOf(480, 272), listOf(240, 240), listOf(400, 240)),
                     screens(man + ("screens" to JSONArray("[[480,272],[240,240],[400,240]]"))))
        // none given: the record's max, then 240 x 240
        assertEquals(listOf(listOf(480, 320), listOf(240, 240)), screens(man))
        // only 240 x 240: none
        assertEquals(emptyList<List<Int>>(), screens(man + ("screens" to JSONArray("[[240,240]]"))))
        // no fb1 in "wants": none, whatever "screens" says
        assertEquals(emptyList<List<Int>>(), screens(man - "wants" + ("screens" to JSONArray("[[480,272]]"))))
        r.put("pass", true)
    }

    @Test fun eachSize() {
        name = "fb_each_size"
        val m = man + ("screens" to JSONArray("[[480,272],[400,240],[320,240],[240,240]]"))
        WasmCoreUnderTest(file(m)).use { c ->
            c.boot()
            c.run(100)
            assertEquals(sizes.map { it.toList() }, c.e.screens().map { it.toList() })
            checkPicture(frame(c.e), 240, 240, "boot")             // (240 x 240 at boot: the panel's lcd)
            for (s in sizes + listOf(sizes[0])) {
                c.e.setScreen(s[0], s[1])
                c.run(100)
                val st = c.e.screenStatus()
                assertEquals("asked ${s.toList()}", s.toList(), listOf(st[2], st[3]))
                assertEquals("shown ${s.toList()}", s.toList(), listOf(st[0], st[1]))
                checkPicture(frame(c.e), s[0], s[1], "${s[0]}x${s[1]}")
            }
            val st = c.e.screenStatus()
            assertEquals("resizes", 5, st[4])
            assertEquals("refused", 0, st[5])
            // a size it doesn't offer: refused, the picture as it was
            c.e.setScreen(320, 320)
            c.run(100)
            assertEquals(1, c.e.screenStatus()[5])
            checkPicture(frame(c.e), 480, 272, "after a refusal")
            r.put("resizes", st[4])
        }
        r.put("pass", true)
    }

    @Test fun mirrorAsks240() {
        name = "fb_mirror"
        val m = man + ("screens" to JSONArray("[[480,272],[400,240],[320,240],[240,240]]"))
        WasmCoreUnderTest(file(m)).use { c ->
            c.boot()
            c.e.setScreen(480, 272)
            c.run(100)
            checkPicture(frame(c.e), 480, 272, "wide")
            // whatever takes 240 x 240 (rfme_preview: thumbnails, Diagnostics) gets the wide frame squared, centred on
            // black: 480 x 272 at half size is 240 x 136, 52 rows of black above and below
            val sq = ByteArray(240 * 240 * 4)
            c.e.preview(0, sq)
            val sf = Triple(240, 240, sq)
            assertEquals("black above", 0, px(sf, 120, 10))
            assertEquals("black below", 0, px(sf, 120, 240 - 10))
            assertEquals("red, scaled", RED, px(sf, 2, 52 + 2))
            assertEquals("yellow, scaled", YELLOW, px(sf, 237, 52 + 133))
            // a mirror (the user's FM-1, the Move): 240 x 240 asked, the panel's lcd shown
            c.e.testFbMirror(true)
            c.run(100)
            var st = c.e.screenStatus()
            assertEquals(1, st[6])
            assertEquals(listOf(240, 240), listOf(st[2], st[3]))
            checkPicture(frame(c.e), 240, 240, "mirrored")
            // the host's wish kept: back to it when the mirror goes
            c.e.testFbMirror(false)
            c.run(100)
            st = c.e.screenStatus()
            assertEquals(0, st[6])
            checkPicture(frame(c.e), 480, 272, "after the mirror")
            // a power cycle: the firmware boots at 240 x 240, the size asked again
            assertEquals(null, c.e.powerCycle())
            c.run(100)
            st = c.e.screenStatus()
            assertEquals(listOf(480, 272), listOf(st[2], st[3]))
            checkPicture(frame(c.e), 480, 272, "after a power cycle")
        }
        r.put("pass", true)
    }

    @Test fun squareFirmwareUnchanged() {
        name = "fb_square_unchanged"
        val p = File(root, "labels_core.rfm1").also { f -> assets.open("firmware/labels_core.rfm1").use { i -> f.outputStream().use { i.copyTo(it) } } }
        WasmCoreUnderTest(p.path).use { c ->
            c.boot()
            c.e.setScreen(480, 272)                               // (asked of a firmware without fb1: nothing happens)
            c.run(500)
            assertTrue(c.e.screens().isEmpty())
            val st = c.e.screenStatus()
            assertEquals(listOf(240, 240), listOf(st[0], st[1]))
            val f = frame(c.e)
            assertEquals(240, f.first)
            val sq = ByteArray(240 * 240 * 4)
            c.e.preview(0, sq)
            assertArrayEquals("rfme_preview_wide gives rfme_preview's bytes", sq, f.third)
        }
        // and the cart without fb1 in "wants": its 240 x 240 screen only
        WasmCoreUnderTest(file(man - "wants")).use { c ->
            c.boot()
            c.e.setScreen(480, 272)
            c.run(100)
            checkPicture(frame(c.e), 240, 240, "no fb1")
            assertEquals(0, c.e.screenStatus()[4])
        }
        r.put("pass", true)
    }

    companion object {
        // the cart's colours (RGB565 widened as lcdToRGBA does)
        const val RED = 0xFF0000
        const val GREEN = 0x00FF00
        const val BLUE = 0x0000FF
        const val YELLOW = 0xFFFF00
        const val WHITE = 0xFFFFFF
        const val BG = 0x000084
        const val ORANGE = 0xFFA600
    }
}
