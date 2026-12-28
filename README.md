# Pintino

A simple Android app for coloring pictures and painting, made for children.

![Start screen, coloring a castle, color by number, connect the dots, tracing a letter and mirror painting](docs/screenshot.png)

## Features

- **Start screen** with six choices: color a picture, paint on an empty canvas, mirror painting,
  color by number, connect the dots, or trace letters, numbers and shapes.
- **Coloring pictures in eight topics** (animals, vehicles, nature, houses & fantasy, mandala,
  Christmas, dinosaurs and people), each ordered from simple to harder. The black outlines always
  stay on top, so they cannot be painted over.
- **Tools** in the dock at the bottom, one of them always active: coloring pen, pen, fill bucket,
  stamps and eraser. Undo (6 steps), clear and save are at the top.
  The coloring pen stays inside the area where the stroke starts, so it never paints
  over a line; it is the default tool for pictures. On the empty canvas it treats the
  child's own painted lines as borders.
- **Colors** above the board: ten basic colors (red, orange, yellow, light and dark green, light and
  dark blue, purple, black and white) and a rainbow swatch that opens 70 more colors, skin tones included.
  On narrow phones the colors scroll sideways.
- **Wallpapers** (rainbow, glitter, grass, gift wrap, hearts, water, starry sky, leopard, bricks) paint
  a pattern instead of a color, with every tool. Their button sits right next to the colors. The pattern is fixed to the canvas, so areas fit together
  evenly, and a wallpapered area can be filled over again with one tap of the fill bucket.
- **Stamps** (circle, heart, star, flower, butterfly, paw, smiley, fish) in the current color or
  wallpaper; dragging leaves a trail. The stamp tool in the dock shows the current stamp, and tapping
  it again opens the others. In a picture, stamps are stickers: they lie on top of the black lines,
  pens and the fill bucket paint beneath them, and the eraser takes them off.
- **Mirror painting** has its own place on the start screen: an empty canvas where every stroke,
  stamp and fill is mirrored from left to right, or, with the second mirror button at the end of the
  tool dock, into all four corners, so scribbles turn into butterflies and snowflakes. Dashed lines
  show the mirror axes; they are not saved. Coloring pictures and the plain empty canvas have no mirror.
- **Color by number** (eight pictures): every area carries a numbered label in its color, and the
  palette holds only the numbered colors. The fill bucket only fills an area with its own color; a wrong
  color makes the label wiggle. When all areas are done, the picture sparkles (it is only saved
  with the Save button); after a moment, three other pictures are offered (those not finished yet first) with a
  button to keep painting. Finished pictures get a golden star in the list.
- **Connect the dots** (eight pictures, from 5 to 21 dots): the child draws from dot to dot, or taps
  them one after the other, and each line snaps into place. The next dot pulses, so it works without
  reading numbers. When the picture is complete, it opens on the paint screen to be colored.
- **Trace** letters A–Z, numbers 0–9 and shapes: a green dot shows where to start and an arrow which
  way to go. Following the dotted line paints it in color; lifting the finger keeps what is done.
  When a glyph is complete, the next one follows.
- **Three sizes** below the board: thin, medium and thick pens and erasers, or small, medium and large
  stamps. The fill bucket has no size.
- **Comic look** (shared with Findino): a sunny yellow page with halftone dots, white cards with
  inked outlines and hard shadows, Bangers headings and Baloo 2 text (fonts in `app/src/main/assets/fonts`).
- **Save** stores the picture as PNG in the gallery under `Pictures/Pintino`.
- English and German texts; the tools are icons only, so no reading is needed.

## Download

Ready-made APKs are on the [releases page](https://github.com/ortic/Pintino/releases).
Download the `.apk` on an Android phone and open it to install; Android will ask you
to allow installing apps from the browser or file manager first.

## Requirements

- Android 10 (API 29) or newer on the device
- JDK 17 and the Android SDK (platform 35) to build

## Build

Point Gradle at your JDK and Android SDK, then build the debug APK:

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`.

Instead of `ANDROID_HOME` you can create a `local.properties` file in the project
root containing `sdk.dir=/path/to/Android/Sdk`.

## Install

With a phone connected (USB debugging enabled) or an emulator running:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Project layout

Plain Kotlin on the Android framework, without external libraries.

| Path | Contents |
| --- | --- |
| `app/src/main/java/com/ortic/pintino/MainActivity.kt` | Start screen |
| `app/src/main/java/com/ortic/pintino/PictureSelectActivity.kt` | Topics, then the pictures of one topic |
| `app/src/main/java/com/ortic/pintino/PaintActivity.kt` | Paint screen: toolbar, colors, wallpaper and stamp menus, sizes, saving |
| `app/src/main/java/com/ortic/pintino/PaintView.kt` | Drawing surface: strokes, stamps, flood fill by paint id, coloring-pen mask, sparkles, undo |
| `app/src/main/java/com/ortic/pintino/StrokeRenderer.kt` | Draws strokes and stamps in a color or wallpaper |
| `app/src/main/java/com/ortic/pintino/Wallpaper.kt` | The wallpaper patterns, drawn as seamless tiles |
| `app/src/main/java/com/ortic/pintino/Stamp.kt` | The stamp shapes |
| `app/src/main/java/com/ortic/pintino/Ui.kt` | Topics and their pictures |
| `app/src/main/res/drawable/pic_*.xml` | Coloring pictures |
| `app/src/main/res/drawable/ic_*.xml` | Icons |

## Adding a coloring picture

1. Create a vector drawable `app/src/main/res/drawable/pic_<name>.xml` with a square
   viewport and black stroked paths. Areas that should be fillable must be fully
   enclosed by lines.
2. Add it to a topic in the `CATEGORIES` list in `Ui.kt`, at the place that matches
   how hard it is (simple pictures first).

## iOS

The `ios/` folder holds an iOS version (iPhone and iPad, iOS 17 or newer) with the same screens
and features, written in Swift with UIKit and built with [xtool](https://xtool.sh), so it builds
on Linux and Windows (WSL) as well as on a Mac, without Xcode projects.

| Path | Contents |
| --- | --- |
| `ios/Sources/PintinoCore/` | Everything without UIKit: path data and vector drawable parsing, flood fill, game data, texts. Also builds and is tested on Linux |
| `ios/Sources/Pintino/` | The app: screens, drawing surface, stamps, wallpapers, games |
| `ios/Sources/Pintino/Resources/drawable/` | Copies of the Android drawables, which the app draws itself |
| `ios/scripts/sync_resources.py` | Copies the drawables and generates `Strings.swift` from the Android `strings.xml` files |
| `ios/scripts/make_icon.py` | Renders the launcher icon as `ios/Resources/AppIcon.png` |

The Android resources stay the source: after adding a picture or a text there, run
`python3 ios/scripts/sync_resources.py` and add the picture to `categories` in
`ios/Sources/PintinoCore/Games.swift`.

Build and run on a connected iPhone or iPad:

```bash
xtool setup        # once: Apple ID sign-in and the iOS SDK from Xcode.xip
cd ios
xtool dev          # builds, signs and installs on the connected device
```

The core and its tests also run with a plain Swift toolchain, without the iOS SDK:

```bash
cd ios && swift test
```

## Known limitations

- Leaving the paint screen discards an unsaved drawing without a warning.
- GitHub releases are debug builds signed with the debug key in this repository.

## Publishing a release

Pushing a version tag builds the APK on GitHub Actions and publishes it as a release:

```bash
git tag v1.1
git push origin v1.1
```

## Google Play

Google Play needs an app bundle signed with a private upload key. Create the key once
(keep `upload.jks` and its passwords backed up; they are ignored by git), then fill in
`keystore.properties` from `keystore.properties.example`:

```bash
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
cp keystore.properties.example keystore.properties   # then enter the passwords
./gradlew bundleRelease
```

The bundle is `app/build/outputs/bundle/release/app-release.aab`. Raise `versionCode` in
`app/build.gradle.kts` for every upload. In CI, the `PINTINO_UPLOAD_*` environment variables
can be used instead of `keystore.properties`. The privacy policy for the store listing is
[docs/privacy-policy.md](docs/privacy-policy.md). The screenshots, feature graphic and icon
for the listing are in [docs/store](docs/store) (English) and [docs/store/de](docs/store/de) (German).
