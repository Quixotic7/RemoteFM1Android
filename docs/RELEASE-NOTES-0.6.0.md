# RemoteFM1 for Android 0.6.0

The menu keeps your place, and firmwares are quicker to collect and tidy:

- The menu remembers where you were. Firmware and Get firmware keep their scroll and search when you go back or close
  the sheet, and pulling the sheet down opens the page you closed it on, scrolled as it was, submenus too.
- Back goes back. Android's back gesture now does what the page's back row does, on every page (before, it jumped to
  Controls).
- Firmware comes first in Controls, with its name and version. The firmware list and the playing firmware's own page
  are now apart: tap a firmware's row to open its page (States, Safety copies, About), and back returns to the list you
  picked it from.
- Install all, in Get firmware: installs everything the list shows (with its filter and search), after telling you the
  size. It keeps going with the sheet closed, keeps the screen on, and stops after three failures in a row.
- Clean up old versions, in Get firmware and on the Firmware page: removes older versions of firmwares you have newer
  ones of, the one playing too, which moves to its newest version and takes its sound along.
- Your sounds follow a firmware between its built-in and downloaded versions: a firmware starts from the memory you
  saved last, whichever of the two wrote it, with a safety copy of both. Reset clears both.

Fixes
- With hundreds of firmwares installed, Get firmware opens in about 1 s (was 5.6), the Firmware page in 1 s (1.7) and
  the roulette in about 1.2 s (6.9), measured with 305 installed.
- When a newer app's built-in firmware took over from a download, its older memory showed and what you had played
  seemed gone. A later download could also start from an old memory after a clean up.
- Just opening an older version of a firmware no longer makes its memory count as the latest.
- The Firmware page says where an imported firmware's Delete is: open it, About this firmware has Delete.

Everything from 0.5.1 is here too: USB headphones, wide screens for Fantasy CFW firmwares, firmware roulette and
search, the Ableton Move as a controller, skins, Fantasy CFW, audio input, the firmware list, editor, cartridge and
battery features.

Install
1. Download RemoteFM1-0.6.0.apk below on your phone or tablet.
2. Open it and allow your browser or file manager to install apps when Android asks.
3. Samsung: turn off Auto Blocker while you install (Settings › Security and privacy › Auto Blocker).
4. It installs over any earlier version and keeps your states, firmwares and settings.

You need Android 10 or newer on an arm64 phone or tablet. For the panel, an FM-1 with the RemoteFM1 firmware.

What I tested: the unit tests (316), and this APK starting and playing on the Android emulator. Install all of 305
firmwares, Clean up old versions and memory carried from ChoralRoot 0.26.1 to 0.46 were tried on the emulator with a
test build of the same code. Not tried on a real phone or tablet yet.

Please report anything that doesn't install, play, save or connect as expected, with your device's model and Android
version: https://github.com/Quixotic7/RemoteFM1Android/issues
