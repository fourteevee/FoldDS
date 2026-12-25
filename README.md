# FoldDS

FoldDS turns a foldable phone into a Nintendo DS. Unfold the phone and you hold an open DS, with the crease as its hinge. Fold it and the DS closes too.

It's a modified version of [melonDS Android](https://github.com/rafaelvcaetano/melonDS-android) 2.0.1, a DS and DSi emulator, and it's free software under the [GPLv3](./LICENSE).

**[Download the latest version](https://github.com/fourteevee/FoldDS/releases/latest)** · [What's new](./CHANGELOG.md)

![The open console as an original DS, a DS Lite and a DSi](./docs/images/styles.png)

## What it does

* **Two screens around the crease.** Each DS screen fills half of the inner display, with the buttons at the sides. Hold the phone so that the crease runs from left to right, flat or
  partly folded. The console turns by itself, even if the phone's auto-rotate is off.
* **A lid that closes.** Folding the phone closes the lid of the emulated DS, so games go to sleep like on the real one. The outer screen shows the closed lid for a moment and then turns
  off.
* **Your DS.** Choose an original DS, a DS Lite or a DSi in any color.
* **Online play with a real DS**, in games that have an online mode, through servers that volunteers run. See [Online play](./docs/online-play.md).
* **Passwords from a photo** for Pokémon Mystery Dungeon: Explorers of Sky. Point the camera at a Friend Rescue password and FoldDS types it into the game. See
  [Password from a photo](./docs/passwords.md).
* **The features of melonDS Android**, such as save states, fast-forward, cheats, sharper 3D, controllers and RetroAchievements.

| Closed, on the outer screen | Online play |
|---|---|
| ![The closed lid](./docs/images/lid.png) | ![The settings for online play](./docs/images/online-play.png) |

## What you need

* A foldable phone with Android 7 or newer and a 64-bit ARM processor. FoldDS is designed for the Google Pixel 10 Pro Fold. Other phones that open like a book should work, but haven't
  been tried. On phones that don't fold, it shows the regular melonDS Android layouts.
* Your own games. **FoldDS doesn't include any games, and please don't ask for them here.** DS games need no other files. DSi mode needs the BIOS, firmware and NAND of your own DSi.

## Getting started

1. Download the APK from the [latest release](https://github.com/fourteevee/FoldDS/releases/latest) and open it on the phone. Android asks once whether your browser may install apps.
2. Open FoldDS and choose the folder with your games. It finds `.nds` files, also inside of `.zip` and `.7z` files.
3. Tap a game and unfold the phone.
4. The palette button above the game list changes the model and the color of the console.

**MENU** has save states, cheats, 3D resolution, rotation, the console's style and the settings. **FAST** turns fast-forward on and off.

New versions install over the old one and keep your games, settings and saves.

## Good to know

* Games that only have local wireless multiplayer can't connect to other consoles.
* Most testing happens on a simulated Pixel 10 Pro Fold with small test programs. If something is off on your phone, please [report it](https://github.com/fourteevee/FoldDS/issues).
* **Privacy:** FoldDS has no ads and no tracking. It uses the internet for online play, and for RetroAchievements if you sign in. Password photos are read on the phone and aren't saved
  or sent.

## Building it

```
git clone --recurse-submodules https://github.com/fourteevee/FoldDS.git
cd FoldDS
./gradlew :app:assemblePlayStoreProdDebug
```

[Building FoldDS](./docs/building.md) lists the tools that this needs and explains where to find things in the code.

## Credits

* [melonDS Android](https://github.com/rafaelvcaetano/melonDS-android) by Rafael Caetano and its contributors, the app that FoldDS is made from. Its README is [here](./docs/melonDS-android.md)
* [melonDS](https://melonds.kuribo64.net/) by Arisotura and its contributors, the emulator inside of it
* [pmd-sky-recomp](https://github.com/DarthMDev/pmd-sky-recomp) for the format of the Friend Rescue passwords, and [pmd-sky](https://github.com/pret/pmd-sky) for the rules of the game's
  keyboard
* The people who run [Kaeru WFC](https://kaeru.world/projects/wfc), [SkyTemple](https://wiki.skytemple.org/How_to_connect_to_custom_Wi-Fi_Connection_Servers), WiiLink WFC and YAWFC, which keep DS
  games online

## License

FoldDS is covered by the [GNU General Public License, version 3](./LICENSE), like melonDS Android and melonDS. You may use, change and share it under its terms. The changes to melonDS Android
were made in December 2026 and are listed in the [changelog](./CHANGELOG.md).

FoldDS isn't made, endorsed or supported by Nintendo, The Pokémon Company, Spike Chunsoft, Google or the melonDS team. Nintendo DS, Pokémon and all other names belong to their owners.
