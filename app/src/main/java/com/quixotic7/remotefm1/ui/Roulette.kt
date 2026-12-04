// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Firmware roulette on the Firmware page (the logic: firmware/FirmwareRoulette.kt; the site's: RemoteFM1 a705aa7
// web/site/js/roulette-ui.js). The dice in the page's header brings it up: a big dice, a reel of thumbnails and the
// two pools, Catalog and Downloaded, with their counts. A tap on the dice spins the reel for about a second; it slows
// to a stop on the pick, which then plays (downloaded first through Get firmware's install when it isn't here). A
// download that fails shakes the reel red, the firmware before keeps playing, and Spin again is offered.
package com.quixotic7.remotefm1.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.quixotic7.remotefm1.Mode
import com.quixotic7.remotefm1.firmware.FirmwareRoulette
import com.quixotic7.remotefm1.firmware.FirmwareRoulette.Item
import com.quixotic7.remotefm1.firmware.InstallState
import com.quixotic7.remotefm1.ui.sheet.FirmwareThumb
import com.quixotic7.remotefm1.ui.sheet.ui
import com.quixotic7.remotefm1.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val CELL = 56            // a reel cell, dp
private const val STEP = 62            // a cell and its gap
private const val RUN = 26             // cells before the pick

/** the roulette's state (kept by AppUi: a download goes on when the page closes) */
class RouletteUi(ctx: Context, open: Boolean = false) {
    private val prefs = ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
    private val resolver = ctx.applicationContext.contentResolver
    // (AndroidUiDispatcher.Main carries the frame clock the reel's animation runs on)
    private val scope = CoroutineScope(SupervisorJob() + androidx.compose.ui.platform.AndroidUiDispatcher.Main)

    enum class Kind { GO, OK, BAD, INFO }
    data class Msg(val kind: Kind, val text: String, val getting: String? = null)

    var open by mutableStateOf(open)
    var mode by mutableStateOf(prefs.getString(FirmwareRoulette.MODE_KEY, null)?.takeIf { it in FirmwareRoulette.MODES } ?: "cat")
        private set
    private var recent = FirmwareRoulette.decodeRecent(prefs.getString(FirmwareRoulette.RECENT_KEY, null))
    var busy by mutableStateOf(false)
        private set
    var rolling by mutableStateOf(false)
        private set
    var bad by mutableStateOf(false)
        private set
    var msg by mutableStateOf<Msg?>(null)
        private set
    /** the reel's cells (empty: the pool's first ones, idle) */
    var strip by mutableStateOf<List<Item>>(emptyList())
        private set
    val pos = Animatable(3f)
    val shake = Animatable(0f)
    /** (the DEBUG launch extra) one spin once the page shows */
    var spinOnLaunch = false

    fun pickMode(m: String) {
        mode = m
        prefs.edit().putString(FirmwareRoulette.MODE_KEY, m).apply()
    }

    /** Remove animations (the system's) on: no reel run, no shake */
    private val still: Boolean
        get() = runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

    /** the two pools, without the firmwares that need audio input */
    fun pools(a: AppUi): FirmwareRoulette.Pools {
        val m = a.model
        val store = m.fw.store
        val here = a.firmware.entries.map {
            Item(it.firmwareId, it.name, ain = if (m.audioInMode(it.id) == 2) "needs" else "", selectId = it.id)
        }
        val builtIn = m.catalog.filter { !it.imported }
        val more = store.list(builtIn).filter { store.state(it) == InstallState.NotInstalled }
            .map { Item(it.id, it.displayName, ain = it.ain, available = it) }
        val p = FirmwareRoulette.pools(here, more)
        return FirmwareRoulette.Pools(FirmwareRoulette.runnable(p.cat), FirmwareRoulette.runnable(p.down))
    }

    fun spin(a: AppUi) {
        if (busy) return
        val m = a.model
        val p = pools(a)
        val list = if (FirmwareRoulette.modeNow(mode, p.down.size) == "down") p.down else p.cat
        val current = m.fw.core(m.selected)?.firmwareID
        val f = FirmwareRoulette.pick(list, current, recent)
        bad = false
        if (f == null) {
            msg = Msg(Kind.INFO, if (list.isNotEmpty()) "Only the one playing is here." else "No firmware here.")
            return
        }
        busy = true
        recent = FirmwareRoulette.remember(recent, f.key)
        prefs.edit().putString(FirmwareRoulette.RECENT_KEY, FirmwareRoulette.encodeRecent(recent)).apply()
        msg = null
        // the reel: 26 from the pool, the pick, two after it; the pick lands under the frame
        strip = List(RUN) { list.random() } + f + List(2) { list.random() }
        scope.launch {
            rolling = true
            pos.snapTo(3f)
            if (still) pos.snapTo(RUN.toFloat())
            else pos.animateTo(RUN.toFloat(), tween(1100, easing = CubicBezierEasing(0.12f, 0.72f, 0.2f, 1f)))
            rolling = false
            val id = f.selectId ?: f.available?.let { e ->
                msg = Msg(Kind.GO, f.name, getting = e.id)
                withContext(Dispatchers.IO) { m.fw.store.install(e) }?.let { got -> m.refreshCatalog(); got.key }
            }
            busy = false
            if (id != null && m.fw.core(id) != null) {
                m.select(id)
                if (m.mode != Mode.CORE) m.useMode(Mode.CORE)
                msg = Msg(Kind.OK, "▶ ${f.name}")
                return@launch
            }
            // the firmware before keeps playing
            bad = true
            msg = Msg(Kind.BAD, "Couldn't get ${f.name}. ${m.current?.name ?: "The firmware"} keeps playing.")
            if (!still) shake.animateTo(0f, keyframes { durationMillis = 350; -5f at 90; 5f at 260 })
        }
    }
}

/** the header's small dice: brings the roulette up, or puts it away */
@Composable
fun RouletteHeaderButton(a: AppUi) {
    val r = a.roulette
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(if (r.open) Palette.sheetAccent else Palette.sheetRaised)
        .clickable { r.open = !r.open }.semantics { contentDescription = "Firmware roulette" }.testTag("roulette-toggle"),
        contentAlignment = Alignment.Center) {
        Die(if (r.open) Palette.sheetBackground else Palette.sheetText, 20)
    }
}

/** the panel at the top of the Firmware page */
@Composable
fun RoulettePanel(a: AppUi) {
    val r = a.roulette
    val pools = r.pools(a)
    val now = FirmwareRoulette.modeNow(r.mode, pools.down.size)
    LaunchedEffect(Unit) {
        if (r.spinOnLaunch) { r.spinOnLaunch = false; delay(2500); r.spin(a) }
    }
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
        .background(Brush.linearGradient(listOf(Palette.sheetAccent.copy(alpha = 0.16f), Palette.sheetSurface)))
        .border(1.dp, Palette.sheetBorder, RoundedCornerShape(18.dp)).padding(10.dp).testTag("roulette")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigDie(r.rolling) { r.spin(a) }
            Reel(a, r, if (r.strip.isEmpty()) (if (now == "down") pools.down else pools.cat).take(7) else r.strip, Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ModeChip("Catalog", pools.cat.size, now == "cat") { r.pickMode("cat") }
                ModeChip("Downloaded", pools.down.size, now == "down") { r.pickMode("down") }
            }
        }
        r.msg?.let { Message(a, r, it) }
    }
}

/** the big dice: an up-down press, the pips turning while the reel runs */
@Composable
private fun BigDie(rolling: Boolean, spin: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val turn = remember { Animatable(0f) }
    LaunchedEffect(rolling) {
        if (rolling) while (true) { turn.snapTo(0f); turn.animateTo(360f, tween(500, easing = LinearEasing)) } else turn.snapTo(0f)
    }
    Box(Modifier.size(64.dp)) {
        Box(Modifier.offset(y = 4.dp).size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.35f)))
        Box(Modifier.offset(y = if (down) 3.dp else 0.dp).size(64.dp).clip(RoundedCornerShape(18.dp)).background(Palette.sheetAccent)
            .clickable(press, null) { spin() }.semantics { contentDescription = "Spin: play a random firmware" }.testTag("roulette-spin"),
            contentAlignment = Alignment.Center) {
            Box(Modifier.rotate(turn.value)) { Die(Palette.sheetBackground, 40) }
        }
    }
}

/** a dice face: a rounded square and five pips */
@Composable
private fun Die(color: Color, size: Int) {
    Canvas(Modifier.size(size.dp)) {
        val s = this.size.width / 40f
        drawRoundRect(color, Offset(6 * s, 6 * s), Size(28 * s, 28 * s), CornerRadius(7 * s), style = Stroke(3 * s))
        for ((x, y) in listOf(13.5f to 13.5f, 26.5f to 13.5f, 20f to 20f, 13.5f to 26.5f, 26.5f to 26.5f)) {
            drawCircle(color, 2.6f * s, Offset(x * s, y * s))
        }
    }
}

/** the reel: the cells slide under the frame in the middle; red and shaken after a failed download */
@Composable
private fun Reel(a: AppUi, r: RouletteUi, cells: List<Item>, modifier: Modifier) {
    BoxWithConstraints(modifier.offset { IntOffset(r.shake.value.dp.roundToPx(), 0) }.height(64.dp).clip(RoundedCornerShape(13.dp))
        .background(Palette.sheetBackground)) {
        val left = maxWidth / 2 - (CELL / 2).dp
        Row(Modifier.align(Alignment.CenterStart).wrapContentWidth(Alignment.Start, unbounded = true)
            .offset { IntOffset((left - (r.pos.value * STEP).dp).roundToPx(), 0) },
            horizontalArrangement = Arrangement.spacedBy((STEP - CELL).dp)) {
            for (f in cells) FirmwareThumb(a.firmware.thumbnail(f.key), f.key, f.name, 10, Modifier.size(CELL.dp))
        }
        Box(Modifier.align(Alignment.Center).size((CELL + 6).dp, 60.dp)
            .border(2.5.dp, if (r.bad) Color(0xFFFF5C5C) else Palette.sheetAccent, RoundedCornerShape(12.dp)))
    }
}

/** a pool's chip: its name and count; dimmed with nothing in it */
@Composable
private fun ModeChip(title: String, count: Int, on: Boolean, pick: () -> Unit) {
    Row(Modifier.width(132.dp).height(30.dp).alpha(if (count > 0) 1f else 0.4f).clip(RoundedCornerShape(50))
        .background(if (on) Palette.sheetAccent else Palette.sheetRaised).clickable(enabled = count > 0) { pick() }
        .testTag("roulette-mode-$title").padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val c = if (on) Palette.sheetBackground else Palette.sheetText
        Text(title, style = ui(13, 700, c), maxLines = 1)
        Spacer(Modifier.weight(1f))
        Text("$count", style = ui(13, 700, c.copy(alpha = 0.8f)))
    }
}

/** the line under the reel: getting it (a ring and the percentage), playing, couldn't get it (Spin again) */
@Composable
private fun Message(a: AppUi, r: RouletteUi, m: RouletteUi.Msg) {
    val progress by a.model.fw.store.progress.collectAsState()
    val bg = when (m.kind) {
        RouletteUi.Kind.OK, RouletteUi.Kind.GO -> Color(0xFF3DDC84).copy(alpha = 0.14f)
        RouletteUi.Kind.BAD -> Color(0xFFFF5C5C).copy(alpha = 0.16f)
        RouletteUi.Kind.INFO -> Palette.sheetBackground
    }
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(bg)
        .padding(horizontal = 12.dp, vertical = 6.dp).testTag("roulette-msg"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        var text = m.text
        if (m.kind == RouletteUi.Kind.GO) {
            val p = progress?.takeIf { it.id == m.getting }
            val f = p?.fraction?.toFloat()
            if (f != null) CircularProgressIndicator(progress = { f }, Modifier.size(16.dp), color = Color(0xFF3DDC84), strokeWidth = 2.dp,
                                                     trackColor = Color(0xFF3DDC84).copy(alpha = 0.25f))
            else CircularProgressIndicator(Modifier.size(16.dp), color = Color(0xFF3DDC84), strokeWidth = 2.dp)
            text = "Getting ${m.text}" + (f?.let { " · ${(it * 100).roundToInt()}%" } ?: "")
        }
        Text(text, Modifier.weight(1f), style = ui(14, 600, if (m.kind == RouletteUi.Kind.INFO) Palette.sheetMuted else Palette.sheetText),
             maxLines = 2)
        if (m.kind == RouletteUi.Kind.BAD) {
            Box(Modifier.height(32.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFFC2C2)).clickable { r.spin(a) }
                .testTag("roulette-again").padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text("Spin again", style = ui(13, 700, Color(0xFF3A1717)))
            }
        }
    }
}
