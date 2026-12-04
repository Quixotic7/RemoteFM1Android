# RemoteFM1 for Android 0.4.0

New from the iOS app:

- Firmware roulette: the dice at the top of the Firmware page spins a reel of firmware pictures and lands on one.
  Pick the pool: Catalog (anything on remotefm1.com) or Downloaded. A firmware you have plays at once; one from the
  catalog downloads first, then plays. If the download fails, the current firmware keeps playing and you can spin
  again. Firmwares that need audio input are left out.
- Firmware search: a search box under the sort chips finds firmware by name, id or family. Case and accents don't
  matter, and the words can come in any order ("8 loom" finds LOOM-8). While a search finds something, Get more
  firmware steps aside; with no match, it points you to Get firmware.
- A Built in toggle on the Sort row hides the built-in firmware (remembered between launches).
- Get firmware has its own search: name, id, author and category.
- The search stays visible with the keyboard up: the box moves to the top and the results fit above the keys.
- Get firmware lists each firmware once (seven were listed twice under two ids).
- A new install starts with the firmware running on This tablet, so it plays without an FM-1. Installs that have
  played before start where they were.

Everything from 0.3.0 is here too: the Ableton Move as a controller, skins, Fantasy CFW, audio input, the firmware
list, editor, cartridge and battery features.

Install
1. Download RemoteFM1-0.4.0.apk below on your phone or tablet.
2. Open it and allow your browser or file manager to install apps when Android asks.
3. Samsung: turn off Auto Blocker while you install (Settings › Security and privacy › Auto Blocker).
4. It installs over any earlier version and keeps your states, firmwares and settings.

You need Android 10 or newer on an arm64 phone or tablet. For the panel, an FM-1 with the RemoteFM1 firmware.

What I tested: the unit tests (306) and the instrumented suite (128) on the Android emulator, the Move end to end
against Move Remote's simulator, and the search with the on-screen keyboard. Not tried on a phone or tablet yet.

Known issues
- On some Samsung/Qualcomm devices sound through the FM-1's own USB audio doesn't play and can make the FM-1 drop off
  USB. It stays off unless you turn on Settings › Sound through USB devices (experimental).

Please report anything that doesn't install, play, save or connect as expected, with your device's model and Android
version: https://github.com/Quixotic7/RemoteFM1Android/issues
