# Building FoldDS

You need:

* JDK 21
* Android SDK with platform 37 and CMake 3.22.1
* Android NDK 28.0.13004108
* Git. The build uses it to patch the emulator core

```
git clone --recurse-submodules https://github.com/fourteevee/FoldDS.git
cd FoldDS
./gradlew :app:assemblePlayStoreProdDebug
```

The APK is in `app/build/outputs/apk/playStoreProd/debug`. The debug version is called FoldDS Dev and can be installed next to the regular one. If Gradle doesn't find the SDK, set `ANDROID_HOME` or put
`sdk.dir=<path>` in `local.properties`.

| Option | |
|---|---|
| `-Pabis=x86_64` | Build for the Android emulator instead of phones |
| `-PndkPath=<path>` | Use an NDK that isn't inside of the SDK |

Run the unit tests with `./gradlew :app:testPlayStoreProdDebugUnitTest`.

## Release version

`./gradlew :app:assemblePlayStoreProdRelease` needs a key to sign the app with. Put these lines in `local.properties`, which Git ignores:

```
MELONDS_KEYSTORE=<path to your keystore>
MELONDS_KEYSTORE_PASSWORD=<password of the keystore>
MELONDS_KEY_ALIAS=<name of the key>
MELONDS_KEY_PASSWORD=<password of the key>
```

Android only installs a new version over an old one if both are signed with the same key, so your own build can't replace a downloaded one. Uninstall that one first, which also deletes its data.

## Where things are

| | |
|---|---|
| `app/src/main/java/me/magnum/melonds/foldds` | Almost everything that FoldDS adds |
| `…/foldds/ConsoleGeometry.kt` | Where the screens and buttons are |
| `…/foldds/ConsolePainter.kt` | How the three consoles look |
| `…/foldds/FoldConsole.kt` | Folding, the lid and turning |
| `…/foldds/online` | Servers for online play |
| `…/foldds/password` | Reading and typing passwords |
| `app/src/main/cpp/LanDriver.cpp` | The network that the emulated DS sees |
| `patches` | Changes to the emulator core, `melonDS-android-lib`. It's an unchanged submodule, and the build applies the patches |
