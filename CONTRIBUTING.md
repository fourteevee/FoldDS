# Contributing

Bug reports, ideas and pull requests are welcome.

## Reporting a problem

Open an [issue](https://github.com/fourteevee/FoldDS/issues) with your phone model, the Android version, the FoldDS version and what you did. A screenshot or a video helps a lot.

* Please check whether the same thing happens in [melonDS Android](https://github.com/rafaelvcaetano/melonDS-android). If it does, the problem is in the original app, and it's better to report it
  there.
* Don't share games, BIOS files, firmware or links to them. Such posts are removed.

## Changing the code

[Building FoldDS](./docs/building.md) explains the setup.

* Run `./gradlew :app:testPlayStoreProdDebugUnitTest` before you open a pull request.
* Changes to the emulator core go into a file in `patches`, not into the submodule.
* Don't add files from games, not even for tests.
* Contributions are covered by the [GPLv3](./LICENSE), like the rest of the app.
