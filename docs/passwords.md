# Password from a photo

In Pokémon Mystery Dungeon: Explorers of Sky, friends can rescue each other with passwords of 54 characters. FoldDS reads such a password from the camera or a photo and types it into the
game.

## What it works with

* **Game:** Pokémon Mystery Dungeon: Explorers of Sky, North American version. The menu only shows the feature in this game.
* **Passwords:** all three kinds of Friend Rescue passwords, which are rescue requests (SOS), A-OK mail and thank-you mail.
* **Pictures:** the password as the game shows it, for example a photo of another DS or a screenshot.

It can't read handwriting, passwords that someone typed out as text, or Wonder Mail S codes.

## How to use it

1. In the game, open the screen that asks for the Friend Rescue password.
2. Press **MENU** and choose **Password from a photo**. The first time, a note explains the feature.
3. Point the camera at the password. There's no shutter button: it continues as soon as it has read everything. You can also tap **Choose photo**.
4. FoldDS types the password and compares the game's screen with it. Don't touch the screen until it's done.
5. Look it over and tap **END** yourself.

The password replaces anything that you already typed on that screen.

## If it doesn't work

* **It doesn't find the password:** get closer and hold the phone straight. All three rows must be visible and sharp. Avoid reflections.
* **"Something was misread":** compare the text with the photo. Tap a character that is wrong, then the right one. The least certain ones are marked.
* **"The game doesn't react to touches":** turn on "Touch Screen" in the game's options.

## How it knows that a password is right

Every password contains a checksum. FoldDS compares each character with the shapes of the game's font, and only types passwords whose checksum and contents make sense to the game. If they
don't, it asks you to correct the text instead of guessing. Pictures are read on the phone. They aren't saved or sent anywhere.

The format comes from [pmd-sky-recomp](https://github.com/DarthMDev/pmd-sky-recomp), and the rules of the game's keyboard from [pmd-sky](https://github.com/pret/pmd-sky). The code is in
[`foldds/password`](../app/src/main/java/me/magnum/melonds/foldds/password).
