# Maliapp

A simple Android app for coloring pictures and painting, made for children.

![Start screen and paint screen](docs/screenshot.png)

## Features

- **Start screen** with two choices: color a picture or paint on an empty canvas.
- **Six coloring pictures**: butterfly, house, fish, flower, car and cat. The black
  outlines always stay on top, so they cannot be painted over.
- **Tools**: pen, wide translucent marker, fill bucket, eraser, undo (6 steps),
  clear, and save.
- **16 colors**, all visible at once.
- **Save** stores the picture as PNG in the gallery under `Pictures/Maliapp`.
- English and German texts; the tools are icons only, so no reading is needed.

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
| `app/src/main/java/com/ortic/maliapp/PictureSelectActivity.kt` | Grid of coloring pictures |
| `app/src/main/java/com/ortic/maliapp/PaintActivity.kt` | Paint screen: toolbar, palette, saving |
| `app/src/main/java/com/ortic/maliapp/PaintView.kt` | Drawing surface: strokes, flood fill, undo |
| `app/src/main/res/drawable/pic_*.xml` | Coloring pictures |
| `app/src/main/res/drawable/ic_*.xml` | Icons |

## Adding a coloring picture

1. Create a vector drawable `app/src/main/res/drawable/pic_<name>.xml` with a square
   viewport and black stroked paths. Areas that should be fillable must be fully
   enclosed by lines.
2. Add it to the `PICTURES` list in `Ui.kt`.

## Known limitations

- Pen sizes are fixed.
- Leaving the paint screen discards an unsaved drawing without a warning.
- Only a debug build is set up; a release build needs a signing key.
