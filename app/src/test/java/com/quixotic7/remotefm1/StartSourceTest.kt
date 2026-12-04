// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// (iOS 567dc7f) where the firmware runs at launch: the saved choice, else My FM-1 for an install that has played
// before and This tablet for a new one.
package com.quixotic7.remotefm1

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StartSourceTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun newInstallPlaysHere() {
        val dir = File(tmp.root, "cores")
        assertEquals("no folder yet", Source.TABLET, AppModel.startSource(null, dir))
        dir.mkdirs()
        File(dir, "notes.txt").writeText("x")
        assertEquals("nothing played", Source.TABLET, AppModel.startSource(null, dir))
        File(dir, "rfm1-loom8.bin").writeBytes(ByteArray(4))
        assertEquals("played before", Source.FM1, AppModel.startSource(null, dir))
        assertEquals("the saved choice wins", Source.TABLET, AppModel.startSource("tablet", dir))
        assertEquals(Source.FM1, AppModel.startSource("fm1", File(tmp.root, "empty")))
    }
}
