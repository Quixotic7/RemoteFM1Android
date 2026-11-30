// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Tests/RFMKitTests/FirmwareStoreTests.swift (testVersionOrder,
// testFileNames, testSiteCatalog, testGitHubRelease, testMerge, testInstallState; d629aa0's rebuild state and
// FirmwareListingTests.testCatalogEditorAndPort's feed half): version order, the two feeds read
// from saved copies of their answers (resources/firmware: iOS's fixtures, trimmed), the merge, the install state.
package com.quixotic7.remotefm1.firmware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FirmwareFeedsTest {
    private fun entry(id: String, version: String, sha: String, size: Long, urls: List<String>) =
        AvailableFirmware(id, name = id.uppercase(), version = version,
            downloads = urls.map { AvailableFirmware.Download(it, "test", sha, size, "$id-$version.rfm1") })

    private fun file(id: String, v: String, sha: String = java.util.UUID.randomUUID().toString()) =
        ImportedFirmware(sha, id, id, v, "", 1)

    @Test fun versionOrder() {
        val less = listOf(
            "1.6.1" to "1.6.10", "0.26.1" to "0.27", "0.12.0-beta.12" to "0.12.0", "0.12.0-beta.2" to "0.12.0-beta.12",
            "1.0-alpha" to "1.0-beta", "1.0-beta" to "1.0-beta.1", "1.0-rc.1" to "1.0", "0.9.9" to "1.0", "1.2" to "v1.10",
            "1.0.0" to "1.0.1", "2" to "10")
        for ((a, b) in less) {
            assertTrue("$a < $b", FirmwareVersion.less(a, b))
            assertFalse("not $b < $a", FirmwareVersion.less(b, a))
        }
        for ((a, b) in listOf("1.0" to "1.0.0", "v1.3" to "1.3", "1.3+build.5" to "1.3", "0.11" to "0.11")) {
            assertEquals("$a == $b", 0, FirmwareVersion.compare(a, b))
        }
        assertTrue(CoreRef.older("1.6.2-beta.1", "1.6.2"))
    }

    @Test fun fileNames() {
        assertEquals("choralroot" to "0.26.1", FeedSnapshot.idAndVersion("choralroot-0.26.1.rfm1"))
        assertEquals("fizz" to "0.12.0-beta.12", FeedSnapshot.idAndVersion("fizz-0.12.0-beta.12.rfm1"))
        assertEquals("hortator-bt" to "1.0", FeedSnapshot.idAndVersion("hortator-bt-1.0.rfm1"))
        assertEquals("x0x" to "v2.1", FeedSnapshot.idAndVersion("x0x-v2.1.rfm1"))
        assertNull(FeedSnapshot.idAndVersion("noversion.rfm1"))
        assertNull(FeedSnapshot.idAndVersion("amb-1.3.zip"))
    }

    @Test fun siteCatalog() {
        val s = FeedSnapshot.parse(FakeRfm1.catalogJSON, FirmwareFeed.REMOTEFM1)
        assertEquals(7, s.details.size)                                 // (every firmware: details for the other feeds)
        assertEquals(listOf("fizz", "s1vave"), s.firmware.map { it.id }.sorted())  // (only those with an .rfm1)
        val fizz = s.firmware.first { it.id == "fizz" }
        assertEquals("FIZZ", fizz.name)
        assertEquals("0.12.0-beta.12", fizz.version)
        assertEquals("Michael P Jones (Quixotic7)", fizz.author)
        assertEquals("Groovebox", fizz.category)
        assertEquals("FM TONE step sequencer", fizz.summary)
        assertTrue(fizz.about.startsWith("A step sequencer for FM TONE"))
        assertTrue(fizz.beta)
        assertEquals(1, fizz.downloads.size)
        assertEquals("https://remotefm1.com/fw/fizz-0.12.0-beta.12.rfm1", fizz.downloads[0].url)
        assertEquals("e511348e9716f3144e7e4b7679a2a563af093322c7b9d2ed043d03fd5508bd99", fizz.sha256)
        assertEquals(1_260_254L, fizz.size)
        assertEquals("fizz-0.12.0-beta.12.rfm1", fizz.fileName)
        assertThrows(FeedSnapshot.ParseError::class.java) { FeedSnapshot.parse("<html>".toByteArray(), FirmwareFeed.REMOTEFM1) }
    }

    @Test fun gitHubRelease() {
        val s = FeedSnapshot.parse(FakeRfm1.releaseJSON, FirmwareFeed.RELEASES)
        assertEquals(listOf("amb", "choralroot", "coralflower", "felucca", "s1vave"), s.firmware.map { it.id })
        val a = s.firmware[0]
        assertEquals("1.3", a.version)
        assertEquals(FakeRfm1.AMB_SHA, a.sha256)
        assertEquals(214_629L, a.size)
        assertEquals("https://github.com/Quixotic7/RemoteFM1FW/releases/download/2026-10-29/amb-1.3.rfm1", a.downloads[0].url)
        assertEquals("", a.name)                                        // (filled in by the merge)
        assertThrows(FeedSnapshot.ParseError::class.java) {
            FeedSnapshot.parse("{\"message\":\"Not Found\"}".toByteArray(), FirmwareFeed.RELEASES)
        }
    }

    @Test fun merge() {
        val site = FeedSnapshot.parse(FakeRfm1.catalogJSON, FirmwareFeed.REMOTEFM1)
        val rel = FeedSnapshot.parse(FakeRfm1.releaseJSON, FirmwareFeed.RELEASES)
        val m = FeedSnapshot.merge(listOf(site, rel))
        assertEquals(listOf("amb", "choralroot", "coralflower", "felucca", "fizz", "s1vave"), m.map { it.id })   // (by name)
        val s1 = m.first { it.id == "s1vave" }
        assertEquals(listOf(FirmwareFeed.REMOTEFM1.name, FirmwareFeed.RELEASES.name), s1.downloads.map { it.feed })
        assertEquals(1, s1.downloads.map { it.sha256 }.toSet().size)
        // a release-only file: the catalog's details, the file's version (the catalog's 0.27 is the FM-1 package's)
        val cr = m.first { it.id == "choralroot" }
        assertEquals("ChoralRoot", cr.name)
        assertEquals("0.26.1", cr.version)
        assertEquals("Chords", cr.category)
        assertEquals("https://github.com/Quixotic7/ChoralRootFM1", cr.sourceURL)   // (the repo, not 0.27's tag)
        assertFalse(cr.about.isEmpty())
        val amb = m.first { it.id == "amb" }
        assertEquals("AMB-1", amb.name)
        assertEquals("MPL-2.0", amb.license)
        assertTrue(amb.sourceURL.contains("fm1-amb"))
        // no site catalog: the name from the id
        assertEquals("Coralflower", FeedSnapshot.merge(listOf(rel)).first { it.id == "coralflower" }.name)
        // a newer version in a later feed wins, with only its own download
        val newer = rel.copy(feed = FirmwareFeed(FirmwareFeed.Kind.GITHUB, "https://example.com/feed", "an author's feed"),
            firmware = listOf(entry("amb", "1.4", "ab", 9, listOf("https://example.com/amb-1.4.rfm1"))))
        val amb2 = FeedSnapshot.merge(listOf(site, rel, newer)).first { it.id == "amb" }
        assertEquals("1.4", amb2.version)
        assertEquals(1, amb2.downloads.size)
        assertEquals("AMB", amb2.name)                                  // (the entry's own name; empty fields from the others)
        assertEquals("MPL-2.0", amb2.license)
        // the merge leaves its input alone (the cached snapshots)
        assertEquals("", rel.firmware.first { it.id == "amb" }.name)
    }

    /** the site's Hub id and the manifest's (trimmed live answers, 2026-11-29): one entry, the manifest's id */
    @Test fun oneEntryWhenTheSiteHasAnotherID() {
        val sha = "84d3adee34011ef2dd8228f8ff7a57a54581e696a9b23a8fad15af0ede9b618e"
        fun site(vararg items: String) =
            FeedSnapshot.parse("{\"firmwares\":[${items.joinToString(",")}]}".toByteArray(), FirmwareFeed.REMOTEFM1)
        fun item(id: String, file: String, v: String, sha: String) = """
            {"id":"$id","name":"Kris Jangle","version":"$v","tag":"Kris Jangle is a Christmas…","license":"MPL-2.0",
             "repo":"doohinkus/kris-jangle","site":"https://doohinkus.github.io/kris-jangle/",
             "rfm1":{"file":"fw/rfm1/$file","fileName":"$file","version":"$v","sha256":"$sha","size":581991}}"""
        fun release(file: String, sha: String) = FeedSnapshot.parse("""{"tag_name":"current","assets":[
            {"name":"$file","size":581991,"digest":"sha256:$sha","browser_download_url":"https://github.com/x/$file"}]}"""
            .toByteArray(), FirmwareFeed.RELEASES)
        val cards = FeedSnapshot.parse("""
            {"firmwares":{"kris_jangle":{"tag":"Christmas carol game","what":"The card's text.","image":"images/kris_jangle.webp",
             "editor":"https://example.com/editor","port":"Kris"}}}""".toByteArray(), FirmwareFeed.FW_CATALOG)
        fun ids(vararg s: FeedSnapshot) = FeedSnapshot.merge(s.toList()).map { it.id }.sorted()
        val s = site(item("krisjangle", "kris_jangle-0.15.rfm1", "0.15", sha))
        val rel = release("kris_jangle-0.15.rfm1", sha)

        // the same file: one entry, both downloads, the card's text, picture, editor and port, the site's other fields
        val e = FeedSnapshot.merge(listOf(s, rel, cards)).single()
        assertEquals("kris_jangle", e.id)
        assertEquals(listOf(FirmwareFeed.REMOTEFM1.name, FirmwareFeed.RELEASES.name), e.downloads.map { it.feed })
        assertEquals("Kris Jangle", e.name)
        assertEquals("MPL-2.0", e.license)
        assertEquals("https://doohinkus.github.io/kris-jangle/", e.site)
        assertEquals(listOf("Christmas carol game", "The card's text.", "https://example.com/editor", "Kris"),
            listOf(e.summary, e.about, e.editor, e.port))
        assertTrue(e.image.endsWith("images/kris_jangle.webp"))
        assertEquals(InstallState.Update("0.14"), e.state(listOf(file("kris_jangle", "0.14"))))
        assertTrue(e.builtIn(listOf(CoreInfo("kris_jangle", version = "0.15"))))
        val d = FeedSnapshot.details(listOf(s, rel, cards))
        assertEquals(setOf("kris_jangle"), d.keys)
        assertEquals("MPL-2.0", d["kris_jangle"]?.license)
        assertEquals("Kris", d["kris_jangle"]?.port)
        assertEquals("the snapshot (the cache) keeps the site's id", listOf("krisjangle"), s.firmware.map { it.id })
        assertEquals(setOf("krisjangle"), s.details.keys)

        // either feed newer (an older cached copy, or not deployed yet): the newer file only
        for ((siteV, relV, from) in listOf(Triple("0.15", "0.16", FirmwareFeed.RELEASES), Triple("0.16", "0.15", FirmwareFeed.REMOTEFM1))) {
            val m = FeedSnapshot.merge(listOf(site(item("krisjangle", "kris_jangle-$siteV.rfm1", siteV, "s$siteV")),
                release("kris_jangle-$relV.rfm1", "r$relV"), cards)).single()
            assertEquals("kris_jangle", m.id)
            assertEquals("0.16", m.version)
            assertEquals(listOf(from.name), m.downloads.map { it.feed })
            assertEquals("MPL-2.0", m.license)
            assertEquals("Christmas carol game", m.summary)
        }
        // a feed offline: the same id
        assertEquals(listOf("kris_jangle"), ids(s, cards))
        assertEquals(listOf("kris_jangle"), ids(rel, cards))
        // a file name without the id: the same SHA-256
        assertEquals(listOf("kris_jangle"), ids(site(item("krisjangle", "game.rfm1", "0.15", sha)), rel))

        // two firmwares whose ids only look alike stay two, on the site too
        assertEquals(listOf("kris_jangle", "krisjangle"), ids(site(item("krisjangle", "krisjangle-0.15.rfm1", "0.15", "aa")), rel))
        val both = site(item("krisjangle", "kris_jangle-0.15.rfm1", "0.15", "aa"),
            item("kris_jangle", "kris_jangle-0.15.rfm1", "0.15", sha))
        assertEquals(listOf("kris_jangle", "krisjangle"), ids(both, rel))
        assertEquals(2, FeedSnapshot.details(listOf(both)).size)
    }

    @Test fun installState() {
        val e = entry("felucca", "1.6.2", "new", 1, listOf("https://x/f.rfm1"))
        assertEquals(InstallState.NotInstalled, e.state(emptyList()))
        assertEquals(InstallState.Update("1.6.1"), e.state(listOf(file("felucca", "1.6.1"))))
        // (iOS d88353e) the same version, another file: a rebuild, offered as an update
        assertEquals(InstallState.Update("1.6.2"), e.state(listOf(file("felucca", "1.6.1"), file("felucca", "1.6.2"))))
        assertEquals(InstallState.Installed("1.6.2"), e.state(listOf(file("felucca", "1.6.2", sha = "new"))))
        assertEquals(InstallState.Installed("1.7"), e.state(listOf(file("felucca", "1.7"))))            // (a newer one by hand)
        assertEquals(InstallState.Installed("0.1"), e.state(listOf(file("other", "0.1", sha = "new")))) // (the same file)
        assertEquals(InstallState.NotInstalled, e.state(listOf(file("felucca", "1.6.1").copy(error = "bad"))))
        assertEquals(InstallState.NotInstalled, e.state(listOf(file("amb", "1.3"))))
        // a built-in core of the same id and version (or newer) hides it; an older built-in one doesn't
        assertTrue(e.builtIn(listOf(CoreInfo("felucca", version = "1.6.2"))))
        assertFalse(e.builtIn(listOf(CoreInfo("felucca", version = "1.6.1"))))
    }

    /** the cache's form (iOS's Codable field names) read back; an older cache without the newer fields still reads */
    @Test fun snapshotRoundTrip() {
        val site = FeedSnapshot.parse(FakeRfm1.catalogJSON, FirmwareFeed.REMOTEFM1, Instant.parse("2026-10-29T10:00:00Z"))
        val back = FeedSnapshot.fromMap(MiniJson.parse(MiniJson.write(site.toMap())).obj())
        assertEquals(site, back)
        val old = """{"feed":{"kind":"github","url":"${FirmwareFeed.RELEASES.url}","name":"x"},"fetched":"2026-10-29T10:00:00Z",
            "firmware":[{"id":"amb","version":"1.3","downloads":[{"url":"https://a/amb-1.3.rfm1","feed":"x","sha256":"","size":5,"fileName":"amb-1.3.rfm1"}]}],
            "details":{}}"""
        val s = FeedSnapshot.fromMap(MiniJson.parse(old).obj())!!
        assertEquals("", s.firmware[0].editor)
        assertEquals(5L, s.firmware[0].size)
    }

    /** (iOS f02182b, FirmwareListingTests.testCatalogEditorAndPort) RemoteFM1FW's catalog may give a firmware's editor
     *  and its USB MIDI port name; they win over the site's (https only) */
    @Test fun catalogEditorAndPort() {
        val site = """{"firmwares":[{"id":"mutabledreams","name":"Mutable Dreams"},{"id":"felucca","name":"Felucca","editor":"https://hugelton.github.io/Felucca/webapp/editor/"}]}""".toByteArray()
        val cat = """{"schema":1,"firmwares":{"mutabledreams":{"editor":"https://mutable-dreams.kidbee85.chatgpt.site/#device-editor","port":"Mutable Dreams FM-1"},"rainbow":{"editor":"http://insecure.example/"}}}""".toByteArray()
        val d = FeedSnapshot.details(listOf(FeedSnapshot.parse(site, FirmwareFeed.REMOTEFM1), FeedSnapshot.parse(cat, FirmwareFeed.FW_CATALOG)))
        assertEquals("https://mutable-dreams.kidbee85.chatgpt.site/#device-editor", d["mutabledreams"]?.editor)
        assertEquals("Mutable Dreams FM-1", d["mutabledreams"]?.port)
        assertEquals("the site's, when the catalog has none", "https://hugelton.github.io/Felucca/webapp/editor/", d["felucca"]?.editor)
        assertEquals("https only", "", d["rainbow"]?.editor ?: "")
        assertEquals("", d["felucca"]?.port)
    }

    /** (iOS fe93170 / e91d519) RemoteFM1FW's catalog: card text by id, its image relative to the catalog, https only;
     *  its text and image win over remotefm1.com's; a bad item is left out */
    @Test fun fwCatalog() {
        val c = FeedSnapshot.parse(FakeRfm1.fixture("fwcatalog-2026-11-01.json").readBytes(), FirmwareFeed.FW_CATALOG)
        assertEquals(setOf("amb", "grimm", "zen1"), c.details.keys)
        assertTrue(c.firmware.isEmpty())
        val img = "https://raw.githubusercontent.com/Quixotic7/RemoteFM1FW/main/catalog/images/"
        assertEquals(img + "grimm.png", c.details["grimm"]?.image)
        assertEquals("Grim drums", c.details["grimm"]?.summary)
        assertTrue(c.details["grimm"]!!.beta)
        assertEquals("", c.details["zen1"]?.image)
        val site = FeedSnapshot.parse(FakeRfm1.catalogJSON, FirmwareFeed.REMOTEFM1)
        val rel = FeedSnapshot.parse(FakeRfm1.releaseJSON, FirmwareFeed.RELEASES)
        assertEquals("2026-10-29", rel.release)
        val d = FeedSnapshot.details(listOf(site, rel, c))
        assertEquals("Catalog text for amb.", d["amb"]?.about)
        assertEquals("AMB-1", d["amb"]?.name)                     // (the site's name kept)
        val amb = FeedSnapshot.merge(listOf(site, rel, c)).first { it.id == "amb" }
        assertEquals(img + "amb.png", amb.image)
        assertEquals("Generative ambient", amb.summary)
        assertFalse(amb.downloads.isEmpty())
        // the cache keeps the new fields (iOS's names)
        val back = FeedSnapshot.fromMap(MiniJson.parse(MiniJson.write(c.toMap())).obj())
        assertEquals(c, back)
        assertEquals(rel, FeedSnapshot.fromMap(MiniJson.parse(MiniJson.write(rel.toMap())).obj()))
    }
}
