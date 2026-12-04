// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Firmware roulette: one tap plays a firmware picked at random (the owner's design, 2026-12-03, cards d1..d10). Pure
// code, after RemoteFM1 a705aa7 web/site/js/roulette.js; ui/Roulette.kt draws it on the Firmware page.
//   - two pools: "cat" (the Catalog: built-in, imported and the catalog's not-installed firmwares, one per firmware
//     id, the installed copy first) and "down" (Downloaded: the built-in and imported ones). The choice is kept;
//     Downloaded with nothing in it spins the Catalog and keeps the choice for later
//   - Favourites and category chips narrow the pool (the app's Firmware page has neither today); search text does not
//   - never the one playing, never one of the last 20 spun (fewer when the pool is small: one is always left)
//   - a firmware that needs audio input is left out (it would be silent)
package com.quixotic7.remotefm1.firmware

import org.json.JSONArray

object FirmwareRoulette {
    const val RECENT = 20
    const val MODE_KEY = "rfm1.roulette.mode"
    const val RECENT_KEY = "rfm1.roulette.recent"
    val MODES = listOf("cat", "down")

    /** a firmware the reel can land on: [key] its firmware id; [selectId] the player's key when it is installed, else
     *  [available] the catalog entry to install; [ain] its audio input: "", "wants" or "needs" */
    data class Item(
        val key: String,
        val name: String,
        val ain: String = "",
        val selectId: String? = null,
        val available: AvailableFirmware? = null,
        val fav: Boolean = false,
        val categories: List<String> = emptyList(),
        val fantasy: Boolean = false,
    ) {
        val installed: Boolean get() = selectId != null
    }

    data class Pools(val cat: List<Item>, val down: List<Item>)

    /** the two pools: Downloaded is what is here; the Catalog adds the not-installed ones, one per firmware id */
    fun pools(installed: List<Item>, catalog: List<Item>): Pools {
        val seen = HashSet<String>()
        val down = installed.filter { seen.add(it.key) }
        val cat = down + catalog.filter { seen.add(it.key) }
        return Pools(cat, down)
    }

    /** the items the chips let through */
    fun narrow(items: List<Item>, fav: Boolean = false, cat: String = "All", fantasyName: String = "Fantasy CFW"): List<Item> =
        items.filter { f ->
            if (fav && !f.fav) false
            else if (cat.isNotEmpty() && cat != "All") (if (cat == fantasyName) f.fantasy else cat in f.categories)
            else true
        }

    /** without the ones that need audio input */
    fun runnable(items: List<Item>): List<Item> = items.filter { it.ain != "needs" }

    /** the pool that spins: "down" only with something in it */
    fun modeNow(mode: String, downloadedCount: Int): String = if (mode == "down" && downloadedCount > 0) "down" else "cat"

    /** an item, or null (nothing but the one playing) */
    fun pick(items: List<Item>, current: String? = null, recent: List<String> = emptyList(),
             rand: () -> Double = Math::random): Item? {
        val seen = HashSet<String>()
        val pool = items.filter { it.key != current && seen.add(it.key) }
        if (pool.isEmpty()) return null
        // the recent ones held back: as many as leaves at least one (the newest held longest)
        val n = minOf(RECENT, pool.size - 1)
        val hold = if (n > 0) recent.takeLast(n).toSet() else emptySet()
        val left = pool.filter { it.key !in hold }
        val from = left.ifEmpty { pool }
        return from[minOf(from.size - 1, (rand() * from.size).toInt())]
    }

    /** the recent ids with this one, the newest last, at most [RECENT] */
    fun remember(recent: List<String>, id: String): List<String> = (recent.filter { it != id } + id).takeLast(RECENT)

    /** the kept list as stored (a JSON array of strings, newest last) */
    fun encodeRecent(recent: List<String>): String = JSONArray(recent).toString()

    fun decodeRecent(s: String?): List<String> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { a.opt(it) as? String }
    }.getOrDefault(emptyList())
}
