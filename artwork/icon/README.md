# Square Sync icon

This folder holds the source of the app's icon: the numbers in `icon.json` and
the script `generate.py`, which makes every icon file in the repository from
them. Nothing here is built into the app.

## The files in the app

The script writes these 16 files outside this folder:

- `app/src/main/res/drawable/ic_launcher_foreground.xml`
- `app/src/main/res/drawable/ic_launcher_foreground_debug.xml`
- `app/src/main/res/drawable/appicon.xml`
- `app/src/main/res/values/ic_launcher_background.xml`
- `app/src/main/res/mipmap-*/ic_launcher.png` (5 files)
- `app/src/main/res/mipmap-*/ic_launcher_round.png` (5 files)
- `app/src/main/ic_launcher-playstore.png`
- `fastlane/metadata/android/en-US/images/icon.png`

## Files

| File | What it is |
|:--|:--|
| `icon.json` | The numbers: colours, the shape of the mark, the debug dot. |
| `generate.py` | Makes all the files below and the 16 files above from `icon.json`. |
| `square-sync-mark.svg` | The mark alone on the 108dp launcher canvas. |
| `square-sync-icon.svg` | The icon as a circle-shaped launcher shows it. |
| `square-sync-icon-debug.svg` | The same for debug builds. |
| `preview.svg` | A sheet of the whole set for people. Open it in a browser. |
| `optional/ic_stat_square_sync.xml` | A 24dp notification icon. Not used by the app; see "Not done here". |

Every file except `icon.json`, `generate.py` and this README is written by the
script. Do not edit those by hand.

## Changing the icon

1. Change the numbers in `icon.json`.
2. Run `python3 artwork/icon/generate.py`.
3. Look at `preview.svg`.
4. Commit `icon.json` together with the files the script rewrote.

`python3 artwork/icon/generate.py --check` writes nothing. It compares the
files on disk with what the script would write and exits with 1 if any differ.
Text files must match byte for byte. PNG files must hold the same pixels,
however they are compressed.

The numbers, all in dp on the 108 x 108 launcher canvas:

| Key | Meaning |
|:--|:--|
| `colours.background` | The background layer of the launcher icon. |
| `colours.mark` | The line. |
| `colours.debug_dot` | The dot that marks debug builds. |
| `mark.half_side` | Half the side of the square, measured on the middle of the line. |
| `mark.corner_radius` | Radius of the four corners. |
| `mark.bend_radius` | Radius of the turn where the line leaves the left side for the centre. |
| `mark.tail` | Straight length at the start of the line, before the first corner. |
| `mark.tip_past_centre` | How far to the right of the centre the arrow tip lies. |
| `mark.head_length`, `mark.head_half_width` | Size of the arrowhead. |
| `mark.stroke` | Width of the line. |
| `debug_dot.x`, `.y`, `.radius` | Place and size of the debug dot. |
| `store_icon_shape` | `square` or `circle`, for the two 512px store icons. |

The script stops with an error if the mark would reach outside the 66dp safe
zone, the part of the canvas that no launcher cuts off.

## How the files are made

- The script needs Python 3.8 or newer and nothing else. It uses no
  third-party packages, starts no other programs and does not use the network.
  It reads `icon.json` and writes only the paths it lists.
- It paints the PNG files itself, using only addition, subtraction,
  multiplication, division and square roots. Those give the same result on
  every machine with standard floating point, so the pixels do not depend on
  where the script runs.
- The launcher mark is drawn with strokes in one colour. The same drawable
  serves as the foreground layer, as the themed-icon layer and as a
  notification icon, as before.
- The PNG launcher icons are for Android 7 and older. They show the icon as a
  circle: a 44dp circle in a 48dp image. `ic_launcher.png` and
  `ic_launcher_round.png` are the same picture on purpose. If lint reports
  `IconDuplicates` for them, that is a warning, not an error.
- The two 512px store icons fill the whole square, as the files they replace
  did. Stores cut their own shape. Set `store_icon_shape` to `circle` for a
  round picture with clear corners.
- The debug launcher mark is the release mark plus a dot. The old one spelled
  "RSD".

## Decisions

Made on 2026-12-31.

- The app is named Square Sync. The mark is Round Sync's arrow drawn as a
  square: one line that runs clockwise and ends pointing right at the centre,
  as theirs does. The corners are rounded and the line is thin.
- No initials. The old launcher icon showed the letters "RS". The same idea
  would now give "SS".
- Not a square inside a square. That is close to the logo of Square, the
  payments company.
- The colours are Petrol `#12505B` for the background and ivory `#F3EEE4` for
  the line. The contrast between them is 7.8 to 1. Petrol is far from the
  green of Round Sync's icon (`#49AC4D`, measured from its PNG files) and from
  the red of the AB fork's (`#C62828`).
- Launchers choose the outline of the icon. The mark is composed for the
  circle, and it lies inside the safe zone, so other outlines do not cut it.

## Not done here

- Nothing but artwork changes. `archivesBaseName`, the fastlane title and
  descriptions, the README badges and links, and the contact in `SECURITY.md`
  still name Round Sync or its maintainers.
- The feature graphic and the four screenshots under `fastlane/` are
  untouched. They are inherited, and they do not show the app's name.
- Notifications: `Services/TriggerService.java` uses
  `R.drawable.ic_launcher_foreground` as the small icon in two places. That
  drawable is the full launcher canvas, so the mark comes out small in the
  status bar, as the letters did before. `optional/ic_stat_square_sync.xml`
  is the mark cropped for 24dp. To use it, copy it to
  `app/src/main/res/drawable/` and point both `setSmallIcon` calls at it. It
  is not applied because it changes code.
- No Android build and no lint run was done where these files were made. The
  drawables were checked by drawing them with a second program, and the PNG
  files were compared with librsvg's drawing of the same shapes: the mean
  difference per colour channel was below 1 of 255 at every size, with the
  largest differences on single pixels at the edges.

## Provenance

The mark and the script were made for this fork on 2026-12-31 with Claude, an
AI assistant, to the maintainer's directions. No third-party artwork, fonts
or libraries are used: every shape comes from the numbers in `icon.json`.
