// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Copied from RemoteFM1IOS 0d1a98b RFMKit/Sources/RFMCore/include/RFMEngine.h; changes: Android. The slots are one
// libfm1core_<id>.so per core in the app's native library folder (rfms_*, below); no host parameters (rfme_hp_*,
// rfme_render_events: the AU's), no audio workgroup (rfme_set_workgroup, rfme_use_output_workgroup), no
// AVAudioSourceNode (RFMOboe.h plays the engine instead); status.realtime says which priority the core thread got.
// RFMEngine (M3): FM-1 firmware cores.
//
// SLOTS (rfms_*), Android: each core is libfm1core_<id>.so in the folder rfms_scan is given (the app's
// nativeLibraryDir; the APK's libraries are extracted there). A core's state is its image's globals; an instance
// loads its own copy (android_dlopen_ext with ANDROID_DLEXT_FORCE_LOAD), so any number can run, and unloading it lets
// the copy go. The registry is process-wide and thread-safe (not for the audio thread). rfms_info_t.slots is 1 for
// every core found; retired counts copies whose image did not leave memory on unload (kept, never reused).
//
// THE ENGINE (rfme_*): one loaded core (a backend: RFMCoreBackend.h) run by FM1VST's device clock on ONE thread at a
// time (core-api/fm1core.h's threading contract): the engine's core thread, which renders ahead of the audio callback
// (RFME_CLOCK_AUDIO) or runs by the wall clock when there is no audio (RFME_CLOCK_TIMER, the sound dropped), or the
// caller (RFME_CLOCK_CALLER, tests). fm1remote's design
// (RemoteFM1 host/tools/fm1remote/engine.h) with FM1VST's panel mapping (plugin/Processor.cpp):
//   panel -> core   the FM-1's events (RemoteLink's queue) and rfme_event's, applied in Device's between hook, in order
//   core -> FM-1    the LCD, the LEDs (as RemoteFM1's planes) and PLAY green, into RemoteLink's triple buffer and the
//                   engine's preview at most every 50 device ms and only when they changed
//   core -> files   the flash image copied by the clock every 30 device s when flash_dirty moved, or when asked; the
//                   caller writes it (never on the audio thread)
//   host -> core    (M4, the AUv3) host MIDI at its frame in the render (rfme_render_midi): FM1VST's mapping (notes
//                   53.. on the keys' channel, or any, play the keys, with the host's velocity, transposed by octaves;
//                   everything else, and the key notes too if asked, to the core's midi_in as USB-MIDI packets)
//   core -> host    (M4) the core's midi_out_take packets, to the AU's MIDI output (rfme_midi_out_take)
//   controller      (M8) a MIDI controller's messages (rfme_midi_in) take host MIDI's path on the core thread; learn
//                   and the learned map (rfme_set_midi_map) come first there, for host MIDI too
// Load, boot, unload and power cycle run on one control thread (the main thread) with the clock stopped
// (rfme_set_clock(NONE) waits until the clock is out). Nothing in rfme_render allocates or locks.
//
// RENDER AHEAD (M7): with RFME_CLOCK_AUDIO the audio callback never runs the core. The core thread renders into a
// lock-free ring, kept `target` frames ahead (the largest host buffer seen + a headroom, 6 ms by default: a slow
// screen redraw in frame() is absorbed there); rfme_render copies from the ring, queues the host's MIDI stamped with
// its frame, and wakes the core thread. So the sound is `latency` frames later than the callback's own time
// (rfme_latency, rfme_status.latency_frames), host MIDI too, exactly (at its frame + latency), and the core's MIDI out
// keeps its place in the stream (rfme_midi_out_take_at). What the core hasn't made in time is silence, counted
// (underruns). The core thread runs at audio priority (Android: SCHED_FIFO where allowed, else nice -19).
#ifndef RFMENGINE_H
#define RFMENGINE_H
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// ---- slots
typedef struct {
    char id[32], name[64], version[48], family[32], license[48], gated[96];
    char source_url[256];
    uint32_t abi, flash_size;
    int slots;                  // FM1Core_<id>_<n>.framework found
    int in_use, retired;        // slots held now; slots retired (their image stayed loaded)
} rfms_info_t;
// finds the cores (libfm1core_<id>.so) in dir; probes each one's descriptor (ABI 5..6). Returns how many cores.
int rfms_scan(const char *dir);
// the same with the cores `list` names (one libfm1core_<id>.so a line, # comments), looked for in dir by path,
// without listing it
int rfms_scan_list(const char *dir, const char *list);
int rfms_count(void);
int rfms_info(int i, rfms_info_t *out);             // 1: filled
int rfms_find(const char *id, rfms_info_t *out);    // 1: found
// the core's credits (fm1core_credits: NULL for ABI 5): copied into buf (n bytes, NUL-terminated); returns the full
// length (0: none)
uint32_t rfms_credits(const char *id, char *buf, uint32_t n);
// where the slots were found (the last scan's directories, "; "-separated) and the scan's problems ("" none)
uint32_t rfms_dirs(char *buf, uint32_t n);
uint32_t rfms_errors(char *buf, uint32_t n);
// how the last scan found its cores: "dir listing", "list file", "" none
uint32_t rfms_source(char *buf, uint32_t n);

// ---- the engine
typedef struct rfmc rfmc_t;
typedef struct rfme rfme_t;
enum { RFME_CLOCK_NONE = 0, RFME_CLOCK_AUDIO, RFME_CLOCK_TIMER, RFME_CLOCK_CALLER };
// button labels and knob roles, as fm1core.h's FM1P_B_* / FM1P_E_* (for rfme_matrix_button / _encoder)
enum { RFME_B_FX, RFME_B_SEL, RFME_B_ENV, RFME_B_LFO, RFME_B_EDIT, RFME_B_GLO, RFME_B_HOME, RFME_B_SAVE, RFME_B_ARP,
       RFME_B_SEQ, RFME_B_PLAY, RFME_B_REC, RFME_B_OCTDN, RFME_B_OCTUP };
enum { RFME_E_SELECT, RFME_E_ALGO, RFME_E_PRESETS, RFME_E_K1, RFME_E_K2, RFME_E_K3, RFME_E_K4 };

// link: the FM-1 (RFMCore's rfmc_t) whose panel this engine plays and shows on while attached, or NULL (headless)
rfme_t *rfme_new(rfmc_t *link);
void rfme_free(rfme_t *e);      // the clock stopped, detached, the core shut down and its slot released

// control thread, any clock (each stops the clock while it works, then gives it back)
int rfme_load(rfme_t *e, const char *core_id, char *err, uint32_t n);   // a free slot of the core; 0: failed (err)
int rfme_boot(rfme_t *e, const uint8_t *flash, uint32_t n);             // power-on from the image (NULL / 0: fresh)
void rfme_unload(rfme_t *e);                                             // shutdown(), the slot released
// a firmware reboot (halted()): the image kept (flash_sync, copied), the slot reloaded, booted from the image, which is
// also offered to rfme_take_flash for saving. 0: failed (err)
int rfme_power_cycle(rfme_t *e, char *err, uint32_t n);
// attached: the engine takes the link's panel events and publishes to it; the link's own producer (the test pattern)
// stands aside (rfmc_set_external)
void rfme_attach(rfme_t *e, int on);

// who runs the clock; waits until the previous owner has left it
void rfme_set_clock(rfme_t *e, int owner);
int rfme_clock(rfme_t *e);
// (real-time safe) the audio stream rfme_render plays now: a new value whenever one starts (a core loaded, booted,
// unloaded or power cycled, the clock changing hands), 0 while none does (no core booted, not RFME_CLOCK_AUDIO). Host
// MIDI a render queued for an earlier stream is dropped (it was meant for the core before); the current stream's
// never is, also in its first renders. The AU starts its host clock again on a new stream (Start or Song Position)
uint32_t rfme_stream(rfme_t *e);

// RFME_CLOCK_AUDIO: n frames at `rate` into L and R (silence while not booted or not the owner). Real-time safe.
void rfme_render(rfme_t *e, float *L, float *R, uint32_t n, double rate);
// ---- host MIDI (M4)
typedef struct {
    uint32_t offset;            // the frame in this render it applies at (events in order)
    uint8_t len;                // 1..3 (a channel or system message; SysEx is not passed here)
    uint8_t data[3];
} rfme_midi_t;
// RFME_CLOCK_AUDIO: rfme_render with host MIDI applied at each event's frame (+ the latency). Returns 1 when the
// core's audio played (some frames of it), 0 silence (not booted, not the clock's owner, the ring still filling).
// Real-time safe: no locks, no allocation, no waits (offline: bounded waits for the core thread).
int rfme_render_midi(rfme_t *e, float *L, float *R, uint32_t n, double rate, const rfme_midi_t *ev, uint32_t nev);
// (any thread) the ring's target: the largest host buffer seen (at least min_buffer_frames) + headroom_us (default
// 6000, 0 frames); applies from the next render on
void rfme_set_latency(rfme_t *e, uint32_t headroom_us, uint32_t min_buffer_frames);
// the latency now, in frames at the render's rate (a host event to its sound; the core's audio behind the callback's
// time); before the first render, what it will be at `rate` with `buffer`-frame renders
uint32_t rfme_latency(rfme_t *e, double rate, uint32_t buffer);
// (any thread) offline rendering (a host's bounce): a render waits (bounded) for the core thread instead of playing
// silence where frames are missing. Default off
void rfme_set_offline(rfme_t *e, int on);
// (any thread) FM1VST's settings: the channel whose notes play the keys (RFME_KEYS_ANY, the default; 1..16; or
// RFME_KEYS_OFF: notes on other channels go to the firmware's midi_in), transpose -2..2 octaves (0), key notes also
// to the firmware (0), and the learned map on (1; off: it is kept, mapped messages flow on as if unmapped, learn
// still works)
enum { RFME_KEYS_OFF = -1, RFME_KEYS_ANY = 0 };
void rfme_set_midi(rfme_t *e, int key_channel, int transpose, int key_notes_to_firmware, int use_map);
// the core's MIDI out kept for rfme_midi_out_take (1: the AU has a MIDI output, kept while the audio ring is made;
// 2: kept on every clock (the app's web managers); 0: counted and dropped)
void rfme_midi_out_enable(rfme_t *e, int on);
// (a web manager) one whole SysEx message (F0 .. F7, up to ~12 KB) to the core's midi_in, fed as fast as the core takes
// it; any thread but the audio callback (serialised with rfme_midi_in). 1: queued; 0: not one SysEx message, or no
// room now (try again shortly)
int rfme_sysex_in(rfme_t *e, const uint8_t *data, uint32_t len);
// (the battery, PerfGuard) the core's screen drawn (frame()) every `ms` device ms: 15 by default, slower when nobody
// sees it or when a Wasm core can't keep up; any thread (iOS dfbc827, 3828820)
void rfme_set_frame_ms(rfme_t *e, uint32_t ms);
// (any thread) the core thread at audio priority (1, the default: SCHED_FIFO or nice -19), or an ordinary thread at
// nice -19 (0): for an interpreted core, whose screen redraws overrun any real-time budget (iOS 14c9b96)
void rfme_set_realtime(rfme_t *e, int on);

// ---- (ain1) live audio input for an .rfm1 that lists it (RemoteFM1 web/engine/API.md section 6; iOS 23bba90, c47ac4f)
// the running core: 0 takes no input; 1 its manifest "wants" ain1; 2 "needs" it
int rfme_ain_mode(rfme_t *e);
// (any thread) input live (1) or off (0); latency_frames: the round trip at 44.1 kHz, 0 unknown (the core gets
// rfm1_audio_in_info on a change); target_frames: the input ring's level (its own delay, part of the round trip; 0
// keeps it)
void rfme_ain_set(rfme_t *e, int state, uint32_t latency_frames, uint32_t target_frames);
// (the host's input thread) interleaved stereo int16 at 44.1 kHz
void rfme_ain_push(rfme_t *e, const int16_t *stereo, uint32_t frames);
// (the host's real-time input thread) float input at its own rate, resampled to 44.1 kHz (linear) into the ring;
// right nullptr: mono, on both channels. No allocation, no locks
void rfme_ain_push_f32(rfme_t *e, const float *left, const float *right, uint32_t frames, double rate);
// frames given as silence because none had come, frames dropped (the ring full, or fallen behind)
void rfme_ain_stats(rfme_t *e, uint32_t *short_frames, uint32_t *dropped_frames);
// the render thread, after rfme_render_midi: one USB-MIDI packet of the core's that falls in the frames that render
// played; 0: none. _at also gives its frame in that render (the same latency as the audio)
int rfme_midi_out_take(rfme_t *e, uint32_t *pkt);
int rfme_midi_out_take_at(rfme_t *e, uint32_t *pkt, uint32_t *offset);

// ---- (M8) MIDI from a controller, and the learned map (the website's js/midi-map.js)
// (any thread but the audio thread; serialised inside) one channel message (1..3 bytes) from a controller, for the
// core thread: as host MIDI (learn, the learned map, then notes play keys, the rest to the core's midi_in), or with
// to_firmware straight to the core's midi_in (not learnt, not mapped, no keys: the OMX-27's Keyboard view). Applied
// before the next chunk the core thread renders (TIMER: its next tick; CALLER: the next rfme_run_ms). 0: dropped
// (the queue is full, or not a channel message)
int rfme_midi_in(rfme_t *e, const uint8_t *data, uint32_t len, int to_firmware);

enum { RFME_SRC_CC = 0, RFME_SRC_NOTE = 1 };
// targets: 0..6 the knob roles (RFME_E_* order), RFME_T_MASTER, RFME_T_BUTTON + label (RFME_B_*: 8..21)
enum { RFME_T_MASTER = 7, RFME_T_BUTTON = 8 };
// a CC on an encoder: abs a pot (the change since its last value), rel64 binary offset (65 = +1), rel2c two's
// complement (127 = -1), relsign sign bit (65 = -1)
enum { RFME_MAP_ABS = 0, RFME_MAP_REL64 = 1, RFME_MAP_REL2C = 2, RFME_MAP_RELSIGN = 3 };
typedef struct {
    uint8_t src;                // RFME_SRC_*
    uint8_t channel;            // 0..15
    uint8_t number;             // the CC or note number, 0..127
    uint8_t target;             // RFME_T_* or a knob role
    uint8_t mode;               // RFME_MAP_* (an encoder's CC; otherwise ignored)
} rfme_map_entry_t;
// (control thread, one writer) the learned map, whole (n <= 512; a note on a knob or MASTER is ignored), and the
// knob speed (0.5, 1 or 2; else 1). A source whose target is new starts again; whatever the old map held is let go.
// Kept across loads and power cycles (an engine setting). As midi-map.js: a mapped message is consumed (it plays no
// key, never reaches midi_in); encoders turn by whole detents (fractions carry), buttons press on note-on / CC >= 64
// and are down while any of their sources is; a MASTER pot waits until it reaches MASTER (rfme_panel_t.master_pot)
void rfme_set_midi_map(rfme_t *e, const rfme_map_entry_t *map, uint32_t n, float speed);
// (any thread) learn armed: every CC and note-on from the host or rfme_midi_in (and the note-off of a note it took)
// goes to the learn queue instead of anywhere else
void rfme_learn(rfme_t *e, int armed);
// (one reader, not the audio thread) the next message in the learn queue: 1 and its 3 bytes; 0 none
int rfme_learn_take(rfme_t *e, uint8_t msg[3]);
// RemoteMidi.c's rule (fm1_remote_midi_candidate): 1 when a MIDI endpoint may be an FM-1 (USB 1209:0001; without the
// USB property, "FM-1" in the device's or the endpoint's name; never an updater port). has_usb 0 for Bluetooth MIDI
int rfme_fm1_candidate(int has_usb, int32_t usb_id, const char *device_name, const char *endpoint_name);

// RFME_CLOCK_CALLER (tests): `ms` device milliseconds on this thread; the sound measured, then dropped
typedef struct {
    uint64_t frames;
    double rms;                 // over both channels, full scale 1.0
    int32_t peak;               // the largest |sample| (int16)
    uint32_t hash;              // FNV-1a over the samples (each int16 as 16 bits), for bit-exact comparisons
} rfme_audio_t;
void rfme_run_ms(rfme_t *e, uint32_t ms, rfme_audio_t *out);

// a panel event as the FM-1 sends it (RFMC_EV_KEY / BUTTON / ENC / MASTER, matrix ids; any thread but the clock's,
// one producer), applied in the clock's between hook like the unit's. 0: the queue is full
int rfme_event(rfme_t *e, uint8_t type, uint8_t index, int16_t value);
// the same with a key down's velocity (TOUCH: 1..127; 0 none given, kRemoteVel 100)
int rfme_event_vel(rfme_t *e, uint8_t type, uint8_t index, int16_t value, uint8_t vel);
int rfme_matrix_button(rfme_t *e, int label);   // the matrix id of a label (after boot), -1
int rfme_matrix_encoder(rfme_t *e, int role);   // the matrix encoder of a knob role (after boot), -1

// ---- the on-screen panel (the app's faceplate): the core's panel state besides the LCD, for a UI to poll (30-60 Hz).
// The clock publishes it every 8 device ms when it changed, through a triple buffer: lock-free, never blocking the
// audio thread. The on-screen controls go in through rfme_event, as the FM-1's do.
typedef struct {
    uint32_t seq;               // moves when anything below changed (0: nothing published yet)
    uint32_t keys;              // note keys held now (the unit's, the screen's and host notes): bit k = key k
    uint32_t labels;            // buttons held now, by label (bit RFME_B_*)
    int32_t enc[7];             // per knob role (RFME_E_*): detents turned clockwise since power-on, anyone's turns
    int32_t master;             // the MASTER pot as the core has it, 0..1023
    uint8_t key_led[27];        // each note key's LED level 0..255 (fm1core.h FM1P_LED_*: 176+ lit, 96 mid, 40 dim, 12 faint)
    uint8_t btn_led[14];        // each button's LED level, by label (RFME_B_*)
    uint8_t play_green;         // PLAY's green LED level
    uint8_t booted;             // 1: a core is running (the values above are its)
    // (M8) a learned MASTER pot waiting to pick MASTER up: where the pot is, 0..1023; -1 none (MASTER set by a pot)
    int16_t master_pot;
    uint16_t pickup_seq;        // moves each time a pot starts waiting (the UI: "turn the pot to <master>%")
} rfme_panel_t;
// the newest panel state (one reader thread, any but the clock's); returns its seq (0: none yet; out zeroed)
uint32_t rfme_panel(rfme_t *e, rfme_panel_t *out);

// ---- the firmware's own button names (fm1core.h button_names, FM1P_B_* order: FX SEL ENV LFO EDIT GLO HOME SAVE ARP SEQ
// PLAY REC OCT- OCT+; docs/BUTTON-LABELS.md in RemoteFM1): the running core's, as its descriptor gives them (a native
// core's, or an .rfm1's read through rfm1_layout), "" for none. Whether the faceplate shows them is the host's setting
// ("Firmware's button names"), kept here so every view of this engine reads one value; the fallback rules (trimmed,
// blank: the printed name, OCT-/OCT+ never renamed) are the reader's (RFMKit ButtonNames).
typedef struct {
    uint32_t gen;               // moves on every core change and setting change (rfme_button_names_gen)
    int loaded;                 // 1: a core is loaded (names below are its)
    int use;                    // the setting (default 1)
    char names[14][48];         // UTF-8, NUL-terminated, cut at 47 bytes
} rfme_button_names_t;
// (any thread) the number that moves on a core or setting change: poll it, then read the names when it moved
uint32_t rfme_button_names_gen(rfme_t *e);
// (any thread but the audio thread) the names now; returns gen
uint32_t rfme_button_names(rfme_t *e, rfme_button_names_t *out);
void rfme_set_button_names(rfme_t *e, int use);

typedef struct {
    int loaded, booted, halted, clock, attached;
    uint32_t halt_code;         // halted(): 0x100 | exit code
    int slot;                   // 1..4, 0 none (or a Wasm core: no slots)
    char core_id[32];
    uint32_t dev_ms, lcd_writes, snapshots, events_applied, events_dropped, keys_pressed, midi_out;
    uint32_t key_vel_last, key_lean_last;   // (TOUCH) key << 8 | the key_vel / key_lean last given the core
    uint32_t midi_in, midi_notes, midi_in_dropped;  // (M4) host MIDI messages; of them notes that played a key; lost
    uint32_t shed, cpu_pct, have_stats;   // the core's stats(), read every 500 device ms
    uint64_t renders, render_frames;
    uint32_t render_last_us, render_avg_us, render_max_us, render_last_frames;   // rfme_render's own time
    double rate;                // the last render's rate
    uint32_t flash_size, flash_dirty, flash_copies;
    // (M7) render ahead
    uint32_t latency_frames;    // the latency now (rfme_latency; 0: no render yet)
    uint32_t ring_target;       // frames the core thread keeps in the ring
    uint32_t ring_fill_min;     // the fewest frames the ring held at a render since the reset (~0: none yet)
    uint32_t underruns, underrun_frames;   // renders the ring ran short in; frames played as silence for it
    uint64_t core_wakes, core_frames;      // the core thread's renders (about one per host buffer) and frames made
    uint32_t core_avg_us, core_max_us;     // the core thread's time per render
    uint32_t core_load_pct;     // the core thread's time over the audio's duration
    uint32_t frame_max_us;      // the longest frame() (the firmware's screen redraw)
    int32_t realtime;           // the core thread's priority: 1 SCHED_FIFO, 2 nice -19, 3 ordinary at nice -19
                                // (rfme_set_realtime 0: a Wasm core), 0 none of them
    int32_t workgroup;          // (iOS's audio workgroup: always 0 here)
    uint32_t workgroup_joins;
    char kind[8];               // (M7) the backend: "native" (a slot), "wasm" (an .rfm1 in wasm3), "" none
    // (M8) MIDI messages the learned map took; learn took; passed on to the core's midi_in (host and controller)
    uint32_t midi_mapped, midi_learned, midi_to_core;
    // (the app's background policy) the device ms of the last chunk with sound above -60 dBFS (the audio clock's)
    uint32_t last_sound_ms;
    // (Android) frame() calls since the reset, their average time, calls deferred while the ring was low; the period
    uint32_t frames_drawn, frame_avg_us, frames_deferred, frame_ms;
    int32_t perf_hint;          // (Android 13+) the core thread reports its work to ADPF (1), or the device has none
} rfme_status_t;
void rfme_status(rfme_t *e, rfme_status_t *st);
void rfme_reset_render_stats(rfme_t *e);
// (tests) the core thread's every chunk takes `factor` times as long (a busy wait after it): a slower phone's CPU
void rfme_test_slowdown(rfme_t *e, float factor);
// the LCD last published (any thread but the clock's): if its number differs from `have`, copied as RGBA8888
// (240 x 240 x 4) into rgba; returns its number (0: none yet)
uint32_t rfme_preview(rfme_t *e, uint32_t have, uint8_t *rgba);

// ---- wide screens ("fb1": remotefm1format docs/CAPABILITIES.md "Wide screens (fb1)"). An .rfm1 may draw a screen
// wider than 240 x 240 (up to 480 x 320) when the host asks. rfme_preview always gives 240 x 240 (a wide frame scaled
// to fit, centred on black: thumbnails, Diagnostics); the faceplate reads rfme_preview_wide.
// (any thread but the clock's) the frame last published at its own size: if its number differs from `have` and it
// fits in cap bytes, copied as RGBA8888 (w x h x 4) into rgba; *w, *h its size (240 x 240 before any); its number
uint32_t rfme_preview_wide(rfme_t *e, uint32_t have, uint8_t *rgba, uint32_t cap, uint32_t *w, uint32_t *h);
// (any thread) the sizes the running firmware offers, best first, 240 x 240 among them: up to max pairs into wh
// (w, h, w, h ...); returns how many it has (0: 240 x 240 only). rfme_screens_gen moves when they may have changed
// (a load, a boot, a power cycle: the firmware is back at 240 x 240)
uint32_t rfme_screens(rfme_t *e, int32_t *wh, uint32_t max);
uint32_t rfme_screens_gen(rfme_t *e);
// (any thread) the size the host wants shown (one of rfme_screens; 0, 0: 240 x 240). The clock asks the firmware
// between two calls; while the user's FM-1 or the Move mirrors the screen it asks 240 x 240 instead, and wide frames
// that still come are scaled into 240 x 240 for them. Kept across loads (asked again of each new firmware)
void rfme_set_screen(rfme_t *e, uint32_t w, uint32_t h);
typedef struct {
    uint32_t width, height;     // the size last published
    uint32_t asked_w, asked_h;  // the size last asked of the firmware (240 x 240 after a boot)
    uint32_t resizes, refused;  // rfm1_fb_resize answers 1 / anything else (a size not offered counts as refused)
    int mirror;                 // 1: an FM-1 or a Move mirrors the screen (240 x 240 asked)
} rfme_screen_t;
void rfme_screen_status(rfme_t *e, rfme_screen_t *out);
// (tests) as if a mirror took the screen
void rfme_test_fb_mirror(rfme_t *e, int on);
// (RFME_CLOCK_CALLER or NONE) FNV-1a of the core's LCD as it is now
uint32_t rfme_lcd_hash(rfme_t *e);

// ---- the flash image
uint32_t rfme_flash_size(rfme_t *e);
// a copy the clock made (every 30 device s when dirty, after rfme_request_flash, or a power cycle's); 1: one was
// ready and is now in out (n >= flash size)
int rfme_take_flash(rfme_t *e, uint8_t *out, uint32_t n);
// asks the clock for flash_sync and a copy at its next between hook (then rfme_take_flash)
void rfme_request_flash(rfme_t *e);
// stops the clock, flash_sync, the image now into out, the clock given back; 1: ok
int rfme_final_flash(rfme_t *e, uint8_t *out, uint32_t n);

// ---- the parameter map (RFME_CLOCK_CALLER or NONE: tests)
int rfme_param_get(rfme_t *e, const char *name, int32_t *value);    // 1: found
int rfme_param_set(rfme_t *e, const char *name, int32_t value);
// the first FM1P_PERSIST entry: its name, range and value; 0: none
int rfme_param_persist(rfme_t *e, char *name, uint32_t n, int32_t *min, int32_t *max, int32_t *value);
// (control thread, any clock: the clock stopped for the read; diagnostics and tests) 1: found
int rfme_param_read(rfme_t *e, const char *name, int32_t *value);

// ---- tests
// from the next rfme_load / rfme_power_cycle on, every frame() of the core takes `us` microseconds longer (a busy
// wait on the clock's thread: a stand-in for an interpreted firmware's screen redraw); 0: off
void rfme_test_frame_stall(rfme_t *e, uint32_t us);
// core threads alive in this process (each engine with a clock run has one until rfme_free)
int rfme_test_core_threads(void);
// the calling thread at audio priority (a test's stand-in for an audio callback); 1 FIFO, 2 nice, 0 refused
int rfme_test_realtime(double period_s);
// loads a core that echoes its MIDI in to its MIDI out and plays silence (RFMEchoCore.cpp; rfme_boot next); 1: done
int rfme_test_load_echo(rfme_t *e);

#ifdef __cplusplus
}
#endif

#endif
