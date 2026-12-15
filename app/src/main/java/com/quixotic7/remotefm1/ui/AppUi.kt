// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 App/MainScreen.swift (LaunchOptions, the view per source, the sheet's routes)
// The app screen's state around the AppModel: the faceplate (FaceplateUi, its PanelFeed on the engine), the theme,
// the screen protector, the sheet's page, the full-screen pages (Diagnostics, Bluetooth), the models of the pages
// other milestones fill in, and the launch extras for screenshots (scripts/emu_shots.sh).
package com.quixotic7.remotefm1.ui

import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.quixotic7.remotefm1.AppModel
import com.quixotic7.remotefm1.LinkState
import com.quixotic7.remotefm1.Mode
import com.quixotic7.remotefm1.Source
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.PanelChip
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.ScreenProtector
import com.quixotic7.remotefm1.ui.sheet.DataPagesModel
import com.quixotic7.remotefm1.ui.sheet.FM1PagesModel
import com.quixotic7.remotefm1.ui.sheet.FirmwareEntry
import com.quixotic7.remotefm1.ui.sheet.FirmwarePagesModel
import com.quixotic7.remotefm1.ui.theme.ThemeStore

/** the faceplate's launch extras (adb `am start ... --es view controls`; RemoteFM1IOS's -view, -deck, ...) */
data class UiLaunch(
    val view: String? = null,           // full | controls | screen
    val deck: String? = null,           // buttons | keys
    val knobs: String? = null,          // main | kn
    val sheet: Boolean = false,         // the sheet open
    val sheetPage: String? = null,      // firmware | about | states | safetycopies | midi | audiooutput | settings | install | cart | getfirmware
    val theme: String? = null,          // a theme's name, used without being stored
    val themeEditor: Boolean = false,
    val protector: Boolean? = null,     // on | off (stored)
    val peel: Float? = null,            // the film drawn that far peeled (0..1)
    val displayAlone: Boolean = false,
    val steps: Boolean = false,
    val page: String? = null,           // (A1's) diagnostics | bluetooth | settings
    val installDemo: String? = null,    // (A7) check | writing | finished | cutoff: the install page runs by itself (simulated)
    val cartDemo: Boolean = false,      // (A7) made-up banks on a simulated FM-1
    val fm1Prompt: String? = null,      // (A7) install | unanswered | bluetooth | update: the prompt forced
    val learn: Boolean = false,         // (A6) MIDI learn on (KN1 picked when learnPick is not given)
    val learnPick: String? = null,      // (A6) the control picked in learn mode (a MIDI target id)
    val demoMap: Boolean = false,       // (A6) a few mappings, as if learned (screenshots)
    val sheetScroll: String? = null,    // (A6) the MIDI & audio page scrolled to: knobs | omx
    val openManager: Boolean = false,   // (A6) the running firmware's web editor open
    val openReader: Boolean = false,    // (G, iOS -openreader) the screen reader open
    val modeSource: String? = null,     // (A6) the mode page's mapping (a source id)
    val updateNotice: Boolean = false,  // (F, iOS -updatenotice) the launch notice shown anyway, its dismissal ignored
    val roulette: Boolean = false,      // the Firmware page's roulette open
    val rouletteSpin: Boolean = false,  // (debug) and one spin once it shows (screenshots)
) {
    companion object {
        fun from(b: Bundle?): UiLaunch {
            if (b == null) return UiLaunch()
            fun s(k: String) = b.get(k)?.toString()
            fun flag(k: String) = s(k).let { it == "true" || it == "1" || it == "on" }
            // (A8) the demos (made-up data, a simulated install, a replaced MIDI map) only in debug builds
            val dbg = com.quixotic7.remotefm1.BuildConfig.DEBUG
            fun demo(k: String) = if (dbg) s(k) else null
            fun demoFlag(k: String) = dbg && flag(k)
            return UiLaunch(
                view = s("view"), deck = s("deck"), knobs = s("knobs"), sheet = flag("sheet"), sheetPage = s("sheetpage"),
                theme = s("theme"), themeEditor = flag("themeeditor"),
                protector = s("protector")?.let { it == "on" || it == "true" || it == "1" },
                peel = s("peel")?.toFloatOrNull(), displayAlone = flag("displayalone"), steps = flag("steps"), page = s("page"),
                installDemo = demo("installdemo"), cartDemo = demoFlag("cartdemo"), fm1Prompt = demo("fm1prompt"),
                learn = flag("learn"), learnPick = s("learnpick"), demoMap = demoFlag("demomap"), sheetScroll = s("sheetscroll"),
                openManager = flag("openmanager"), openReader = flag("openreader"), modeSource = s("modesource"),
                updateNotice = flag("updatenotice"), roulette = flag("roulette"), rouletteSpin = demoFlag("roulettespin"),
            )
        }
    }
}

/** the sheet's pages (null: its main page, "Controls") */
enum class SheetPageId(val raw: String) {
    FIRMWARE("firmware"), PLAYING("playing"),           // the list of firmwares; the playing one's own page
    ABOUT("about"), STATES("states"), SAFETY("safetycopies"), GET_FIRMWARE("getfirmware"),
    MIDI("midi"), AUDIO_OUTPUT("audiooutput"), SETTINGS("settings"), INSTALL("install"), CART("cart"),
    MIDI_INPUT("midiinput"), KEY_CHANNEL("keychannel"), MIDI_MODE("midimode"),
    TRANSFER("transfer"),
    MOVE("move");                   // (the Ableton Move: Settings › Ableton Move, MoveSheet.kt)           // (F, iOS 9494ebe) From another device: an opened .rfm1transfer

    companion object { fun of(s: String?) = entries.firstOrNull { it.raw == s } }
}

/** a page over everything (iOS's full-screen covers) */
enum class Overlay { DIAGNOSTICS, BLUETOOTH, MANAGER, READER }

class AppUi(ctx: Context, val model: AppModel, val launch: UiLaunch) {
    private val prefs = ctx.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
    val ui = FaceplateUi()
    /** (A6: process-wide, in AppMidi, so the OMX-27 and MIDI learn keep it across a rotation) */
    val feed: PanelFeed = model.midi.feed
    /** (A6) the MIDI mode page's mapping (its source id) */
    var modeSource by mutableStateOf<String?>(launch.modeSource)
    val themes = ThemeStore(prefs, ThemeStore.tokens(ctx), launch.theme)
    /** (iOS ca42bbc) skins: the user's background image (files/Skins) and a firmware's own */
    val skins = com.quixotic7.remotefm1.ui.theme.SkinStore(
        prefs, java.io.File(ctx.filesDir, "Skins"), com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder,
        fileFor = { sha -> model.fw.library.path(sha).takeIf { it.isFile }?.path },
        background = com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.background,
        post = com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.post)
    /** (MainActivity) the photo picker for the background image; [skinFailed]: the last pick wasn't an image */
    var pickBackground: (() -> Unit)? = null
    var skinFailed by mutableStateOf(false)
    val protector = ScreenProtector(prefs)
    private var pageNow by mutableStateOf<SheetPageId?>(null)
    var page: SheetPageId?
        get() = pageNow
        set(p) {
            if (p == SheetPageId.FIRMWARE || p == SheetPageId.GET_FIRMWARE) firmwareHome = p
            catalogItem = null
            pageNow = p
        }
    /** the firmware whose page Get firmware shows (null: its list) */
    var catalogItem by mutableStateOf<String?>(null)
        private set
    /** the firmware list last shown (Firmware or Get firmware): the status row's firmware name opens it again */
    private var firmwareHome = SheetPageId.FIRMWARE
    /** where the playing firmware's page goes back to: the list it was picked in */
    var playingBack by mutableStateOf(SheetPageId.FIRMWARE)
        private set
    var overlay by mutableStateOf<Overlay?>(null)
    /** where States and Safety copies go back to (null: the main page) */
    var dataBack by mutableStateOf<SheetPageId?>(SheetPageId.FIRMWARE)
    var saveOpen by mutableStateOf(false)
    var buttonNames by mutableStateOf(prefs.getBoolean(KEY_BUTTON_NAMES, true))
        private set
    /** "This phone" or "This tablet" */
    val deviceWord: String = if (ctx.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"
    /** (F) the firmware lists' sort and Get firmware's filter */
    val listPrefs = FirmwareListPrefs.of(ctx)
    /** how far the two firmware lists are scrolled: back, and the sheet opened again, return there (the owner,
     *  2026-12-14; not kept between launches) */
    val firmwareList = LazyListState()
    val catalogList = LazyListState()
    /** the other pages' (Get firmware: a firmware's page) */
    private val scrolls = HashMap<SheetPageId?, ScrollState>()

    /** what pulling the sheet down opens: where it was when closed (the owner, 2026-12-14). Only what was reached by
     *  pulling it down counts; the firmware's name has the two lists (firmwareHome) */
    private class Place(val page: SheetPageId?, val catalogItem: String?, val dataBack: SheetPageId?, val playingBack: SheetPageId,
                        val cartBack: SheetPageId, val scroll: ScrollState)
    private var controls: Place? = null
    private var pulledDown = false
    /** (F) the firmware sidebar (a swipe in from the left edge) */
    var sidebarOpen by mutableStateOf(false)
    /** (F) an opened .rfm1transfer: what came in, or why it wasn't read (the From another device page) */
    var transfer by mutableStateOf<com.quixotic7.remotefm1.data.TransferFile.Report?>(null)
    var transferNote by mutableStateOf("")

    /** (MainActivity) a document picker: [PICK_FIRMWARE], [PICK_BACKUP], [PICK_CART]; the share sheet for a file */
    var pickFiles: ((String) -> Unit)? = null
    var share: ((java.io.File, String) -> Unit)? = null
    /** (MainActivity) the folder picker for Your data */
    var pickFolder: (() -> Unit)? = null

    // the pages other milestones fill in: A4's firmware/ and A5's data/ wired (WiredPages.kt); A7: install/ + cart/
    var firmware: FirmwarePagesModel = AppFirmwarePages(this)
    val appData = AppDataPages(this, ctx)
    var data: DataPagesModel = appData
    val appFm1 = AppFm1Pages(this, ctx, prefs, launch)
    var fm1: FM1PagesModel = appFm1
    /** (the cartridge page) Replace…: the bank slot the picked file goes to; null: added to the list */
    var cartReplaceSlot: Int? = null
    /** (dc771c8) where the cartridge page goes back to: Settings, or the playing firmware's page as RemoteFM1's editor */
    var cartBack by mutableStateOf(SheetPageId.SETTINGS)
    /** the Firmware page's roulette (the dice in its header) */
    val roulette = RouletteUi(ctx, launch.roulette || launch.rouletteSpin).also { it.spinOnLaunch = launch.rouletteSpin }

    init {
        model.engine.setButtonNames(buttonNames)
        loadView(model.source)
        launch.view?.let { FaceplateUi.Page.of(it) }?.let { ui.page = it }
        launch.deck?.let { FaceplateUi.Deck.of(it) }?.let { ui.deck = it }
        launch.knobs?.let { FaceplateUi.KnobSet.of(it) }?.let { ui.knobSet = it }
        ui.stepNumbers = launch.steps || prefs.getBoolean(KEY_STEPS, false)
        launch.protector?.let { protector.set(it) }
        launch.peel?.let { protector.startFold = it }
        page = SheetPageId.of(launch.sheetPage)
        pulledDown = launch.sheet && page == null
        if (launch.sheet || page != null) ui.sheetOpen = true
        if (launch.themeEditor) ui.editorOpen = true
        if (launch.displayAlone) ui.displayAlone = true
        if (launch.demoMap) model.midi.demoMap()
        if (launch.learn) {
            model.midi.startLearn(ui)
            model.midi.learn.pick(launch.learnPick ?: "KN1")
        }
        if (launch.openManager) overlay = Overlay.MANAGER
        if (launch.openReader) overlay = Overlay.READER
        when (launch.page) {
            "diagnostics" -> overlay = Overlay.DIAGNOSTICS
            "bluetooth" -> overlay = Overlay.BLUETOOTH
            "settings" -> { page = SheetPageId.SETTINGS; ui.sheetOpen = true }
        }
    }

    val current: FirmwareEntry? get() = model.current?.let { FirmwareEntry(it) }

    /** (iOS ca42bbc) the image behind the faceplate: the playing firmware's own skin, else the user's background */
    val skin: com.quixotic7.remotefm1.ui.theme.Skin?
        get() = skins.skin(if (model.mode == Mode.CORE) model.selected else null)

    /** (the photo picker's result) read and stored off the main thread */
    fun backgroundPicked(read: () -> ByteArray?) {
        com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.background {
            val ok = runCatching { read()?.let { skins.setImage(it) } }.getOrNull() ?: false
            com.quixotic7.remotefm1.ui.theme.AndroidSkinDecoder.post { skinFailed = !ok }
        }
    }

    val chip: PanelChip
        get() = if (model.source != Source.FM1) PanelChip.EMULATOR else when (model.state) {
            is LinkState.InUse -> PanelChip.IN_USE
            is LinkState.Connected -> PanelChip.LINKED
            else -> PanelChip.SEARCHING
        }

    // (G, iOS 391497e: no page reads what moves at every 66 ms poll) set by the model only on change
    val running: Boolean get() = model.coreRunning

    /** the status row's firmware name: the firmware list last shown, where it was */
    fun openFirmwareList() = openSheet(firmwareHome)

    /** the playing firmware's own page, back to [from] (the list it was picked in) */
    fun openPlaying(from: SheetPageId) {
        playingBack = from
        enter(SheetPageId.PLAYING)
    }

    /** RemoteFM1's editor: the cartridge page, back to the playing firmware's */
    fun openCartEditor() {
        cartBack = SheetPageId.PLAYING
        enter(SheetPageId.CART)
    }

    /** a back row's title: the page it goes to */
    fun backTitle(to: SheetPageId?): String = when (to) {
        null -> "Controls"
        SheetPageId.PLAYING -> current?.name ?: "Firmware"
        SheetPageId.GET_FIRMWARE -> "Get firmware"
        SheetPageId.SETTINGS -> "Settings"
        else -> "Firmware"
    }

    fun scrollOf(p: SheetPageId?): ScrollState = scrolls.getOrPut(p) { ScrollState(0) }

    /** a page opened from the one above it: from its top (back to it: where it was) */
    fun enter(p: SheetPageId) {
        scrolls[p] = ScrollState(0)
        page = p
    }

    /** a firmware's page in Get firmware (null: back to the list) */
    fun openCatalogItem(id: String?) {
        if (id != null) scrolls[SheetPageId.GET_FIRMWARE] = ScrollState(0)
        catalogItem = id
    }

    /** the sheet opened on a page (the firmware lists where they were) */
    fun openSheet(p: SheetPageId? = null) = openSheet {
        if (p == null || p == SheetPageId.FIRMWARE || p == SheetPageId.GET_FIRMWARE) page = p else enter(p)
    }

    /** the sheet opened on the page [go] goes to */
    fun openSheet(go: () -> Unit) {
        leaveControls()
        pulledDown = false
        go()
        ui.sheetOpen = true
    }

    /** the sheet pulled down: on the page it was closed on, scrolled as it was */
    fun pullDown() {
        leaveControls()
        pulledDown = true
        val c = controls
        page = c?.page
        if (c != null) {
            catalogItem = c.catalogItem
            dataBack = c.dataBack
            playingBack = c.playingBack
            cartBack = c.cartBack
            scrolls[c.page] = c.scroll
        }
        saveOpen = false
        ui.sheetOpen = true
    }

    private fun leaveControls() {
        if (!pulledDown) return
        controls = if (page == SheetPageId.TRANSFER) null
            else Place(page, catalogItem, dataBack, playingBack, cartBack, scrollOf(page))
    }

    fun closeSheet() {
        ui.sheetOpen = false
    }

    /** States (Save state…: its field open) or Safety copies, back to [from] */
    fun openData(p: SheetPageId, from: SheetPageId?, saving: Boolean = false) {
        dataBack = from
        saveOpen = saving
        enter(p)
    }

    fun useButtonNames(on: Boolean) {
        buttonNames = on
        prefs.edit().putBoolean(KEY_BUTTON_NAMES, on).apply()
        model.engine.setButtonNames(on)
    }

    fun useStepNumbers(on: Boolean) {
        ui.stepNumbers = on
        prefs.edit().putBoolean(KEY_STEPS, on).apply()
    }

    // ---- the view per sound source (iOS: the last view used with that source)
    private fun viewKey(s: Source) = "rfm1.view.${if (s == Source.FM1) "fm1" else "phone"}"

    fun saveView() {
        prefs.edit().putString(viewKey(model.source), "${ui.page.raw},${ui.deck.raw},${ui.knobSet.raw}").apply()
    }

    private fun loadView(s: Source) {
        val v = prefs.getString(viewKey(s), "")!!.split(",")
        ui.page = FaceplateUi.Page.of(v.getOrNull(0)) ?: FaceplateUi.Page.FULL
        ui.deck = FaceplateUi.Deck.of(v.getOrNull(1)) ?: FaceplateUi.Deck.BUTTONS
        ui.knobSet = FaceplateUi.KnobSet.of(v.getOrNull(2)) ?: FaceplateUi.KnobSet.MAIN
    }

    /** the sound source picked on the sheet (the last view of that source comes back) */
    fun pick(s: Source) {
        if (s == model.source) {
            if (s == Source.FM1) model.useSource(s)
            return
        }
        saveView()
        model.useSource(s)
        loadView(s)
    }

    companion object {
        const val KEY_BUTTON_NAMES = "rfm1.buttonNames"
        const val KEY_STEPS = "rfm1.stepNumbers"
        const val PICK_FIRMWARE = "firmware"
        const val PICK_BACKUP = "backup"
        const val PICK_CART = "cart"
        const val PICK_MOVE = "move"            // (the Ableton Move's projects: .rfmmove / .rfmmoveset)
    }
}
