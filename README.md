# Blockfall

A small falling-block puzzle game for Android phones, with chunky pixel blocks.

## Get it on your phone

Open this link on the phone and install the file it downloads:

https://github.com/jamesembeddedsystems02-star/pots-game-/releases/latest/download/blockfall.apk

Android asks once to allow installs from the browser. The link always holds the newest build, and a new build installs over the old one.

## How to play

Pairs of blocks fall into a well seven blocks wide.

| You do | It does |
| --- | --- |
| Drag left or right | Moves the pair |
| Tap | Turns the pair |
| Drag down | Lowers the pair |
| Swipe down fast | Drops the pair |
| Tap the top strip (score area) | Pauses. The menu has resume, sound on or off, and new game. |

Three or more touching blocks of the same kind break. When blocks fall into a new group and break again, that chain scores double, then triple, and so on.

| Block | What it does |
| --- | --- |
| Dirt, leaf, sand, ice, brick | Break in groups of three or more. Brick appears from level 5. |
| Stone | Never matches. A break next to it cracks it, and a second break next to it destroys it. Appears from level 3. |
| Gold | Never matches. A break next to it collects it for 100 points. |
| Bomb | Destroys every block around it when it lands. Appears from level 2. |

The level goes up every 25 blocks broken, and the blocks fall faster. The game ends when the pile reaches the top of the middle column.

Leaving the app pauses the game and saves it. It is waiting, paused, the next time you open the app. The best score is kept too.

## Code

| File | What is in it |
| --- | --- |
| `app/src/main/java/.../Game.java` | The rules. Plain Java, no Android. |
| `app/src/main/java/.../Textures.java` | The block art, drawn in code. All of it is original. |
| `app/src/main/java/.../GameView.java` | Drawing and touch. |
| `app/src/main/java/.../Tones.java` | The sound effects, made in code. No audio files. |
| `app/src/test/java/.../GameTest.java` | Tests for the rules. |

## Build

Every push to `main` runs the tests, builds the APK and publishes it at the link above (see `.github/workflows/build.yml`).

To build on a computer with the Android SDK and JDK 17:

```
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

## Before a Google Play release

- Check that the name Blockfall is free on Google Play, and pick the final app id in `app/build.gradle`. The id cannot change after the first upload.
- Sign the release with a private key of your own. The key in `app/debug.keystore` is public and is for test builds only.
