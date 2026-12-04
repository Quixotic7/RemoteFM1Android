// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Wide screens ("fb1", remotefm1format 67c42be docs/CAPABILITIES.md "Wide screens (fb1)") in the faceplate: the
// display's bezel for a wide screen, the wide Full layouts against the website's panel.js wideLayout (RemoteFM1
// b6a3d6c: the numbers below are what it gives), the size picked per view, a square firmware's layouts unchanged, and a
// wide frame squared for whatever takes 240 x 240 (centred on black).
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout
import com.quixotic7.remotefm1.ui.faceplate.FaceplateLayout.Kind
import com.quixotic7.remotefm1.ui.faceplate.PRect
import com.quixotic7.remotefm1.ui.faceplate.PSize
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WideScreenLayoutTest {
    private val list = listOf(intArrayOf(480, 272), intArrayOf(400, 240), intArrayOf(320, 240), intArrayOf(240, 240))

    @Test fun bezelForMatchesTheWebsite() {
        // panel.js bezelFor(a, 1e4, 172), (1e4, 270), (358, 226), (754, 430)
        val want = mapOf(
            intArrayOf(480, 272) to listOf(PSize(291f, 172f), PSize(458f, 270f), PSize(358f, 211f), PSize(730f, 430f)),
            intArrayOf(400, 240) to listOf(PSize(276f, 172f), PSize(434f, 270f), PSize(358f, 223f), PSize(691f, 430f)),
            intArrayOf(320, 240) to listOf(PSize(224f, 172f), PSize(352f, 270f), PSize(295f, 226f), PSize(561f, 430f)),
            intArrayOf(480, 320) to listOf(PSize(250f, 172f), PSize(393f, 270f), PSize(329f, 226f), PSize(626f, 430f)),
        )
        for ((s, l) in want) {
            val a = s[0].toFloat() / s[1]
            assertEquals(s.toList().toString(), l, listOf(FaceplateLayout.bezelFor(a, 1e4f, 172f), FaceplateLayout.bezelFor(a, 1e4f, 270f),
                                                          FaceplateLayout.bezelFor(a, 358f, 226f), FaceplateLayout.bezelFor(a, 754f, 430f)))
        }
        assertEquals(6f, FaceplateLayout.bezelPad(100f, 60f))
        assertEquals(12f, FaceplateLayout.bezelPad(458f, 270f))
    }

    @Test fun wideLayoutsMatchTheWebsite() {
        // 480 x 272 (panel.js wideLayout)
        var f = FaceplateLayout.full(Kind.PHONE_PORTRAIT, 480, 272)
        assertEquals(listOf(16f, 96f, 358f, 211f), listOf(f.displayX, f.displayY, f.displaySize, f.displayHeight))
        assertEquals(321f, f.main.y)
        val g = f.kn as FaceplateLayout.KnRow.Grid
        assertEquals(listOf(226f, 321f, 148f, 46f, 8f), listOf(g.c.x, g.c.y, g.c.width, g.c.knob, g.c.rowGap))
        assertEquals(475f, f.buttons.y)
        assertEquals(listOf(95f, 597f, 200f, 48f), listOf(f.oct.x, f.oct.y, f.oct.width, f.oct.height))
        assertEquals(PRect(16f, 657f, 358f, 145f), f.keybed)

        f = FaceplateLayout.full(Kind.PHONE_LANDSCAPE, 480, 272)
        assertEquals(listOf(198f, 20f, 291f, 172f), listOf(f.displayX, f.displayY, f.displaySize, f.displayHeight))
        var row = f.kn as FaceplateLayout.KnRow.Row
        assertEquals(listOf(503f, 291f, 38f), listOf(row.x, row.width, row.knob))
        assertEquals(listOf(503f, 88f, 40f, 38f, 6f), listOf(f.buttons.x, f.buttons.y, f.buttons.bw, f.buttons.bh, f.buttons.gap))

        f = FaceplateLayout.full(Kind.PAD_LANDSCAPE, 480, 272)
        assertEquals(listOf(272f, 88f, 458f, 270f), listOf(f.displayX, f.displayY, f.displaySize, f.displayHeight))
        row = f.kn as FaceplateLayout.KnRow.Row
        assertEquals(listOf(754f, 392f, 58f), listOf(row.x, row.width, row.knob))
        assertEquals(listOf(754f, 234f, 53f, 60f), listOf(f.buttons.x, f.buttons.y, f.buttons.bw, f.buttons.bh))

        f = FaceplateLayout.full(Kind.PAD_PORTRAIT, 480, 272)
        assertEquals(listOf(52f, 88f, 730f, 430f), listOf(f.displayX, f.displayY, f.displaySize, f.displayHeight))
        assertEquals(listOf(538f, 76f), listOf(f.main.y, f.main.knob))
        assertEquals(listOf(272f, 538f, 83f, 40f, 10f), listOf(f.buttons.x, f.buttons.y, f.buttons.bw, f.buttons.bh, f.buttons.gap))
        assertEquals(3, f.buttons.cols)
        assertEquals(4, f.buttons.rows)
        assertEquals(768f, f.oct.y)
        assertEquals(PRect(40f, 838f, 754f, 298f), f.keybed)

        // 480 x 320 (Felucca Unleashed's)
        f = FaceplateLayout.full(Kind.PHONE_LANDSCAPE, 480, 320)
        assertEquals(listOf(198f, 250f, 172f), listOf(f.displayX, f.displaySize, f.displayHeight))
        assertEquals(listOf(462f, 47f), listOf(f.buttons.x, f.buttons.bw))
        f = FaceplateLayout.full(Kind.PAD_LANDSCAPE, 480, 320)
        assertEquals(listOf(393f, 270f), listOf(f.displaySize, f.displayHeight))
        row = f.kn as FaceplateLayout.KnRow.Row
        assertEquals(listOf(689f, 457f, 64f), listOf(row.x, row.width, row.knob))
        f = FaceplateLayout.full(Kind.PHONE_PORTRAIT, 480, 320)
        assertEquals(listOf(30.5f, 329f, 226f), listOf(f.displayX, f.displaySize, f.displayHeight))
        assertEquals(PRect(16f, 672f, 358f, 130f), f.keybed)
    }

    @Test fun everyWideLayoutFitsItsReference() {
        for (k in Kind.entries) for (s in list + listOf(intArrayOf(480, 320))) {
            val f = FaceplateLayout.full(k, s[0], s[1])
            val what = "${k.name} ${s.toList()}"
            assertTrue(what, f.keybed.maxX <= k.ref.w && f.keybed.maxY <= k.ref.h)
            assertTrue(what, f.buttons.x + f.buttons.size.w <= k.ref.w + 1)
            assertTrue(what, f.displayX + f.displaySize <= k.ref.w)
            assertTrue(what, f.displayHeight <= f.displaySize)
            // the display's inner area has the screen's aspect (within a pixel)
            val p = FaceplateLayout.bezelPad(f.displaySize, f.displayHeight)
            assertEquals(what, s[0].toFloat() / s[1], (f.displaySize - 2 * p) / (f.displayHeight - 2 * p), 0.02f)
        }
    }

    @Test fun squareLayoutsUnchanged() {
        for (k in Kind.entries) {
            assertEquals(k.name, FaceplateLayout.full(k), FaceplateLayout.full(k, 240, 240))
            val f = FaceplateLayout.full(k)
            val m = FaceplateLayout.Mapper(k.ref, PSize(k.ref.w * 1.3f, k.ref.h * 1.25f))
            val ds = f.displaySize * m.s
            assertEquals(PRect(m.x(f.displayX) + f.displaySize * m.sx / 2 - ds / 2, m.y(f.displayY), ds, ds), f.displayRect(m))
        }
        for (l in listOf(false, true)) {
            val c = FaceplateLayout.controls(l)
            val m = FaceplateLayout.Mapper(c.ref, c.ref)
            assertEquals(PRect(c.displayX, c.displayY, c.displaySize, c.displaySize), FaceplateLayout.controlsDisplayRect(c, m, 240, 240))
            val w = FaceplateLayout.controlsDisplayRect(c, m, 480, 272)
            assertEquals(c.displaySize, w.w, 0.01f)
            assertTrue(w.h < w.w && w.y > c.displayY)
        }
        // the Screen view: today's square side
        assertEquals(PRect(16f, 247f, 358f, 358f), FaceplateLayout.screenRect(390f, 852f, 240, 240))
        val r = FaceplateLayout.screenRect(390f, 852f, 480, 272)
        assertEquals(358f, r.w, 0.5f)
        assertEquals(195f, r.midX, 0.5f)
        assertEquals(426f, r.midY, 0.5f)
        assertEquals(PRect(60f, 0f, 300f, 300f), FaceplateLayout.aloneRect(420f, 300f, 240, 240))
        assertEquals(PRect(0f, 0f, 480f, 320f), FaceplateLayout.aloneRect(480f, 320f, 480, 320))
    }

    @Test fun pickScreen() {
        val room = { k: Kind, w: Float, h: Float -> { fw: Int, fh: Int ->
            FaceplateLayout.innerWidth(FaceplateLayout.full(k, fw, fh).displayRect(FaceplateLayout.Mapper(k.ref, PSize(w, h))))
        } }
        // a phone on its side at 2.625 device pixels per dp: the best; at 1: none fits, 240 x 240
        assertArrayEquals(intArrayOf(480, 272), FaceplateLayout.pickScreen(list, 2.625f, room(Kind.PHONE_LANDSCAPE, 844f, 390f)))
        assertArrayEquals(intArrayOf(240, 240), FaceplateLayout.pickScreen(list, 1f, room(Kind.PHONE_LANDSCAPE, 844f, 390f)))
        // a tablet on its side at 1: 480 doesn't fit, 400 doesn't, 320 doesn't (inner 314 dp) -> 240
        assertArrayEquals(intArrayOf(240, 240), FaceplateLayout.pickScreen(list, 1f, room(Kind.PAD_LANDSCAPE, 1280f, 800f)))
        // at 1.5 the tablet shows the best (inner 415 dp x 1.5 = 623 >= 480)
        assertArrayEquals(intArrayOf(480, 272), FaceplateLayout.pickScreen(list, 1.5f, room(Kind.PAD_LANDSCAPE, 1280f, 800f)))
        // the first that fits, in the firmware's order
        assertArrayEquals(intArrayOf(400, 240), FaceplateLayout.pickScreen(list, 1f) { fw, _ -> if (fw <= 400) 400f else 300f })
        // 240 x 240 listed first: taken at once
        assertArrayEquals(intArrayOf(240, 240), FaceplateLayout.pickScreen(listOf(intArrayOf(240, 240), intArrayOf(480, 320)), 3f) { _, _ -> 1000f })
        assertArrayEquals(intArrayOf(240, 240), FaceplateLayout.pickScreen(emptyList(), 3f) { _, _ -> 1000f })
    }

    @Test fun squareFrameCentredOnBlack() {
        fun buf(n: Int) = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN)
        // 480 x 272: red top-left 16 x 16, the rest white
        val w = 480
        val h = 272
        val src = buf(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val o = (y * w + x) * 4
            val red = x < 16 && y < 16
            src.put(o, -1); src.put(o + 1, if (red) 0 else -1); src.put(o + 2, if (red) 0 else -1); src.put(o + 3, -1)
        }
        val out = buf(240 * 240)
        FaceplateLayout.squareFrame(src, w, h, out)
        fun at(x: Int, y: Int) = out.getInt((y * 240 + x) * 4)
        val black = 0xFF000000.toInt()
        val white = -1
        val red = 0xFF0000FF.toInt()                   // (R first in memory, little-endian int)
        assertEquals(black, at(120, 51))               // 240 x 136 from row 52
        assertEquals(white, at(120, 52))
        assertEquals(white, at(120, 187))
        assertEquals(black, at(120, 188))
        assertEquals(red, at(0, 52))
        assertEquals(red, at(7, 59))
        assertEquals(white, at(8, 60))
        // a square frame: as it is
        val sq = buf(240 * 240)
        for (i in 0 until 240 * 240) sq.putInt(i * 4, i)
        FaceplateLayout.squareFrame(sq, 240, 240, out)
        for (i in listOf(0, 1, 239, 240, 57599)) assertEquals(i, out.getInt(i * 4))
    }
}
