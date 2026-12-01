# Maliapp

A simple Android app for coloring pictures and painting, made for children.

![Start screen, topics, pictures of one topic and the paint screen](docs/screenshot.png)

## Features

- **Start screen** with two choices: color a picture or paint on an empty canvas.
- **24 coloring pictures in four topics** (animals, vehicles, nature, houses & fantasy),
  each ordered from simple to harder. The black outlines always stay on top, so they
  cannot be painted over.
- **Tools**: coloring pen, pen, fill bucket, eraser, undo (6 steps), clear, and save.
  The coloring pen stays inside the area where the stroke starts, so it never paints
  over a line; it is the default tool for pictures. On the empty canvas it treats the
  child's own painted lines as borders.
- **Three pen sizes** and **five patterns**: plain, rainbow, dots, stars and hearts.
  Patterns work with both pens and with the fill bucket; while painting with a pattern,
  little sparkles twinkle around the finger.
- **16 glowing colors** in one row above the picture; on narrow phones the row scrolls sideways.
- **Starry Night look**: a calm deep-blue sky with stars behind every screen, a floating tool dock
  and the picture on a glowing white board.
- **Save** stores the picture as PNG in the gallery under `Pictures/Maliapp`.
- English and German texts; the tools are icons only, so no reading is needed.

## Download

Ready-made APKs are on the [releases page](https://github.com/ortic/MaliApp/releases).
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
| `app/src/main/java/com/ortic/maliapp/MainActivity.kt` | Start screen |
| `app/src/main/java/com/ortic/maliapp/PictureSelectActivity.kt` | Topics, then the pictures of one topic |
| `app/src/main/java/com/ortic/maliapp/PaintActivity.kt` | Paint screen: toolbar, sizes, patterns, palette, saving |
| `app/src/main/java/com/ortic/maliapp/PaintView.kt` | Drawing surface: strokes, flood fill, coloring-pen mask, sparkles, undo |
| `app/src/main/java/com/ortic/maliapp/StrokeRenderer.kt` | Draws strokes and pattern fills |
| `app/src/main/java/com/ortic/maliapp/Ui.kt` | Topics and their pictures |
| `app/src/main/res/drawable/pic_*.xml` | Coloring pictures |
| `app/src/main/res/drawable/ic_*.xml` | Icons |

## Adding a coloring picture

1. Create a vector drawable `app/src/main/res/drawable/pic_<name>.xml` with a square
   viewport and black stroked paths. Areas that should be fillable must be fully
   enclosed by lines.
2. Add it to a topic in the `CATEGORIES` list in `Ui.kt`, at the place that matches
   how hard it is (simple pictures first).

## Known limitations

- Leaving the paint screen discards an unsaved drawing without a warning.
- Releases are debug builds signed with the debug key in this repository. Publishing
  to an app store needs a proper release build with a private signing key.

## Publishing a release

Pushing a version tag builds the APK on GitHub Actions and publishes it as a release:

```bash
git tag v1.1
git push origin v1.1
```
