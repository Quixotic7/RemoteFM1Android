# RemoteFM1 for Android 0.5.1

USB headphones now work:

- USB-C headphone adapters, USB headsets and USB sound cards are listed in Settings › Audio output. Automatic plays
  through one while it's plugged in, the same as wired headphones. Before, every USB output was hidden, so the sound
  stayed on the speaker.
- Only the FM-1's own USB audio is still kept away from the sound, behind Settings › Sound through the FM-1's USB
  audio (experimental), which was called Sound through USB devices.

Everything from 0.5.0 is here too: wide screens for Fantasy CFW firmwares, firmware roulette and search, the Ableton
Move as a controller, skins, Fantasy CFW, audio input, the firmware list, editor, cartridge and battery features.

Install
1. Download RemoteFM1-0.5.1.apk below on your phone or tablet.
2. Open it and allow your browser or file manager to install apps when Android asks.
3. Samsung: turn off Auto Blocker while you install (Settings › Security and privacy › Auto Blocker).
4. It installs over any earlier version and keeps your states, firmwares and settings.

You need Android 10 or newer on an arm64 phone or tablet. For the panel, an FM-1 with the RemoteFM1 firmware.

What I tested: the unit tests (313), including new ones for a headphone adapter and a USB sound card. Not tried with
real USB headphones yet: the Android emulator can't present a USB audio device.

Known issues
- On some Samsung/Qualcomm devices sound through the FM-1's own USB audio doesn't play and can make the FM-1 drop off
  USB. It stays off unless you turn on Settings › Sound through the FM-1's USB audio (experimental).

Please report anything that doesn't install, play, save or connect as expected, with your device's model and Android
version: https://github.com/Quixotic7/RemoteFM1Android/issues
