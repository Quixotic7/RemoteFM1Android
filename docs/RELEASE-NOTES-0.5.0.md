# RemoteFM1 for Android 0.5.0

Wide screens for Fantasy CFW firmwares (fb1), the same as on remotefm1.com:

- A firmware that asks for a wide screen draws up to 480 x 320 wherever the app has room. Felucca Unleashed 0.39
  draws at 480 x 272.
- The display becomes a rectangle with the same bezel as the square one. This works with the tablet in landscape,
  with a phone either way round, and in the Screen view.
- The app picks the screen size again when you turn the device, change views or load a state.
- While the screen is mirrored to your FM-1 or an Ableton Move, the firmware draws its ordinary 240 x 240 screen.
- Firmwares without wide screens, and the built-in ones, look and work as before.

Everything from 0.4.0 is here too: firmware roulette and search, the Ableton Move as a controller, skins, Fantasy
CFW, audio input, the firmware list, editor, cartridge and battery features.

Install
1. Download RemoteFM1-0.5.0.apk below on your phone or tablet.
2. Open it and allow your browser or file manager to install apps when Android asks.
3. Samsung: turn off Auto Blocker while you install (Settings › Security and privacy › Auto Blocker).
4. It installs over any earlier version and keeps your states, firmwares and settings.

You need Android 10 or newer on an arm64 phone or tablet. For the panel, an FM-1 with the RemoteFM1 firmware.

What I tested:
- the unit tests and the instrumented suite on the Android emulator, including the wide-screen test firmware at
  every size and while mirroring;
- the Move end to end, against Move Remote's simulator;
- Felucca Unleashed 0.39 on a tablet and a phone layout.

Not tried on a phone or tablet yet.

Known issues
- On some Samsung/Qualcomm devices sound through the FM-1's own USB audio doesn't play and can make the FM-1 drop off
  USB. It stays off unless you turn on Settings › Sound through USB devices (experimental).

Please report anything that doesn't install, play, save or connect as expected, with your device's model and Android
version: https://github.com/Quixotic7/RemoteFM1Android/issues
