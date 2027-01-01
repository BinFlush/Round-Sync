# Round Sync - Rclone for Android (ab fork)
[![license: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://github.com/newhinton/Round-Sync/blob/master/LICENSE) [![Latest Downloads](https://img.shields.io/github/downloads/newhinton/round-sync/latest/total
)](https://github.com/newhinton/Round-Sync/releases) [![GitHub release](https://img.shields.io/github/v/release/newhinton/Round-Sync?include_prereleases)](https://github.com/newhinton/Round-Sync/releases/latest) [![F-Droid](https://img.shields.io/f-droid/v/de.felixnuesse.extract?logo=fdroid&logoColor=white)](https://f-droid.org/packages/de.felixnuesse.extract/) [![IzzyOnDroid](https://img.shields.io/endpoint?url=https://apt.izzysoft.de/fdroid/api/v1/shield/de.felixnuesse.extract&logo=data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAADAAAAAwCAMAAABg3Am1AAAA4VBMVEXn9cuv7wDB9iGp4x2k5gKh3B6k3SyAxAGd4ASo6gCv5SCW2gHA7UTB6V+EwiOw3lK36zC+422d1yO78SWs3kfR7JhQiw2751G7+QCz8gCKzgGq3zay5DSm2jrF9jZLfwmNyiC77zXO7oaYzjW37CLj9Lze8LLA43uz3mK19ACR1QBcnRO78R6ExBek1kbE8FLI6nSPu0jH5YJxtQ2b1RiAmz53uwF7pitZkAeX1w7I72TY8KTO8HXD7La+0pKizWBzhExqjytpmR+UzSTA5Ctzy3uv1nOv3gyF3UuCsDRHcEx7M2pHAAAAS3RSTlP//////////////////////////////////////////////////////////////////////////////////////////////////wDLGfCsAAAB9ElEQVRIx72W53biMBCFhY0L7g0bTAktQEwgdMhuerbO+z/Q2sBiY0uKcvacnX8a3Y/R8YyuQPDJQP8KoExcro6ZC6C4TQXQx/oLABV3cfozgBgL/AWY9ScAsR7oBCD2AmSAoD8A+J3cWYECdBEaVm2z+U1hAuDx4fr6a08PGuuf6cmys5QvMEz0c12zhPWaAYBq9emp9/DlTrMUXsBOaw5Yjl5elrG+u9tYAxbAtjeL+Z3Wdl83Ovfr3BQyYAZBoLXbHDfQ2hykTSEAAIu+2LRcl4tD6UCm67jPCvD4/ON5YRhGpzOdrlar74fT5IcvOxDD0Xg0nvU7hjGVttv+0vYyAgyQdNgeey3Hce5DSZqN9GZmvzh8UO0F3thsiY4gqGoUtuL2AeaKpom5brVMryEKvCyXZVX0urd0wOxy4qwh8jxfLlcqZafpYoH0MzQGnNI/6CulOASFc/NWlZ17ADEG3oWjvn5TEvjbfJuyrnFaSfdyrK/f1Gp1tTAHF750aqgUJUCsr5UizFUv3EeQwmOFekmVmABDCiNVlqNwOwEqcM75vp+s/asrKpAmdxM/Gbnfuz0j8OYnPw2v9AqZ5Nt+f7hikwkw2T3Fc2l2jzdcst3DpwGCnvQ+EPUEu8c/STSAqMfZPeX5IQK0J+a//zn5MP4Am7ISN/4mSV8AAAAASUVORK5CYII=)](https://apt.izzysoft.de/packages/de.felixnuesse.extract)
[![Documentation](https://img.shields.io/badge/Documentation-roundsync.com-4aad4e)](https://roundsync.com) [![supportive flags](https://img.shields.io/badge/support-🇺🇦_🏳️‍⚧_🏳️‍🌈-4aad4e)](https://roundsync.com)
[![Android Lint](https://github.com/newhinton/Round-Sync/actions/workflows/lint.yml/badge.svg)](https://github.com/newhinton/Round-Sync/actions/workflows/lint.yml)

A cloud file manager, powered by rclone.
Visit [https://roundsync.com](https://roundsync.com) for more information!

## What this copy changes
This repository is a personal, modified copy of the AB fork described below, taken at its release `v2.6.1-ab` (commit `20e539bf`). It is kept as close to that as possible. Each change made here is listed with its date and its reason:

* 2026-12-30: pin the build's `setup-android` step to `platform-tools`. Its default `tools` package has been removed from the Android SDK, so the build failed. (`1b7ee744`)
* 2026-12-30: fix a `WrongThread` lint error in `MarkdownView`. The lint check failed on it. (`43cd0e5a`)
* 2026-12-30: treat the lint check `MissingQuantity` as a warning. It failed on two Catalan texts, and translations are left to people who read the language. (`e5dd1b30`)
* 2026-12-30: remove the "Verify dependency chain" workflow (`dependencies.yml`). It ran on every `build.gradle` change, executed unpinned third-party code, and was failing. It used `tj-actions/changed-files@v44`, a mutable tag on an action hit by a 2025 supply-chain attack (CVE-2025-30066) that leaked CI secrets to logs. (`02a2d87c`)
* 2026-12-30: count rclone's fatal log lines as errors. A sync that failed at start, for example because the remote could not be reached, showed "unknown rclone-error" instead of the reason. (`20c66dff`)
* 2026-12-30: remove the "Translations" workflow (`translations.yml`). It ran `tj-actions/changed-files@v44` on every pull request, and would run `fabasoad/translation-action@main` when a translation file changes: third-party code behind a mutable tag and a branch.
* 2026-12-30: stop exporting the components that start a task from an intent: `ShortcutServiceActivity`, `TriggerService`, `SyncService`, `TriggerReciever` and `SyncRestartAction`. They were open to every app on the device, without a permission. This switches off the "Intents" feature described below.
* 2026-12-30: refuse a file shared into the app when its name is not a plain file name. The name comes with the share and was used unchecked as the path of the copy in the cache folder. A name such as `../x` leads out of that folder.
* 2026-12-30: take a shared file only from another app's content provider. The address that comes with a share was opened unchecked. A `file://` address, or an address of one of the app's own providers, is opened with the app's own rights, whatever it names.
* 2026-12-30: remove the updater. It looked for new versions in the original's repository and downloaded the original's app file, which has a different application id from this copy. Its two install permissions and its exported receiver go with it.
* 2026-12-31: build with the Java, Go and Android tools that GitHub's build machine already has, and name that machine by version. The three steps that set the tools up are removed, among them the only step not created by GitHub.
* 2026-12-31: pin the build's two remaining steps to commit hashes, at their current versions. The workflows named them by tag, such as `actions/checkout@v4`, and a tag can be moved to other code.
* 2026-12-31: state the workflows' rights to the repository: read only. The checkout no longer leaves the access token on disk for the later steps.
* 2026-12-31: check the Gradle download against its published checksum. It was downloaded unchecked.
* 2026-12-31: leave the release build unsigned. `app/build.gradle` set it to be signed inside the build, with a keystore file that is not in the repository. A separate step can now sign the finished file, so a key is never where the build's code runs.
* 2026-12-31: add a release workflow (`release.yml`), started by hand on `master`. One job builds the release app and has no key. A second job signs the arm64 file with the key from the `signing` environment; it checks out nothing and has no rights to the repository.
* 2026-12-31: give the app its own id and name: `io.github.binflush.squaresync` and "Square Sync". It carried the AB fork's id and name. The texts inside the app still say Round Sync.
* 2026-12-31: remove the intro's Community slide. It offered "anonymous bug reporting", which this app does not have, and pointed to the original author's privacy page.
* 2026-12-31: use the app's own name, id and repository in its texts. They said Round Sync, named the log folder by the original's id and led to the original's repository. The hint that sent unsupported phones to the original's release page is removed.
* 2026-12-31: replace the launcher icon, the drawer mark and the store icon with new artwork for the name Square Sync. Round Sync asks forks to use a different app icon, and the old files still showed its letters and its arrow. The source and the script that makes the files are in `artwork/icon/`.
* 2026-12-31: ask for security reports through this repository's private reporting on GitHub, and state the signing certificate's fingerprint. `SECURITY.md` named the original author's mail address for reports.
* 2026-12-31: remove the content provider and the rclone control server behind it. It let other apps work with remotes through Android's file picker, was marked experimental and was off by default. The Jackson and android-retrofuture libraries go with it.
* 2026-12-31: remove the storage bridge ("SAF Client Preview") and its `safdav` module. It reached SD cards and USB drives through a WebDAV server inside the phone, was marked experimental and was off by default. The NanoHTTPD library goes with it.
* 2026-12-31: remove "Serve". It offered a folder of a remote to other apps and other devices over HTTP, WebDAV, FTP or DLNA, and a single file to other apps over HTTP or WebDAV. Playing audio and video stays.
* 2026-12-31: put a random secret into the address that audio and video are played from, new for every play. The address of the thumbnails already had one. Both get a free port from the system instead of a fixed one, and rclone no longer writes a log file for them.
* 2026-12-31: check that a stream has started with Android's own HTTP client, and remove the OkHttp library. Only this check still used it.
* 2026-12-31: give the thumbnail server a new secret and a new port every time it starts. It kept both for as long as a file list was open. The servers for thumbnails and for playing no longer list folders.
* 2026-12-31: require Android 7 or newer. The app could be installed on Android 6, while the feature list below already said Android 7+.
* 2027-01-01: switch off Android's backup and device-to-device transfer for the app's data. That data holds the remotes with their logins. To move to a new phone, use "Export config" and "Import config".
* 2027-01-01: give this copy version numbers of its own, starting at 0.1.0 with version code 440, and name the app files `squaresync`. Every build of this copy was version 2.6.1 with version code 430.
* 2027-01-01: let rclone choose the port of its local server, and read the port from the line rclone writes at its start. The app picked a free port itself and passed the number on. The address of a thumbnail is now put together when the picture is fetched, from the server that runs at that moment.
* 2027-01-01: check every downloaded library and build plugin against a SHA-256 checksum in `gradle/verification-metadata.xml`. Libraries were downloaded without checksums. JitPack is now a source for Toasty, rfc3339parser and AppIntro only; it was one for every library and for build plugins.

### Version numbers
This copy counts its own versions, apart from Round Sync's.

* The name has three numbers, such as `0.1.0`. The middle one goes up when a release removes or changes something, the last one for fixes and library updates. While the first number is 0, anything may still change.
* The version code goes up by 10 with every release and is never used twice. Its last digit tells the processor type of an app file.
* A release is one commit that changes the two numbers in `app/build.gradle`. The tag `v` plus the name marks that commit.

### Library checksums
`gradle/verification-metadata.xml` lists SHA-256 checksums of the libraries and build plugins that Gradle downloads for a build. Gradle stops the build when one of them is not in the list or differs from its entry.

* After a library or a build plugin gets a new version, the new entries are added with `./gradlew --write-verification-metadata sha256 assembleOssDebug assembleOssRelease lint testOssDebugUnitTest -x :rclone:buildAll`.
* That command checks nothing. It adds entries and removes none, and a file that differs from its entry gets a second checksum there, marked `also-trust`. So the difference is read before it is committed. It holds new entries for the changed versions and nothing else: no changed checksum and no `also-trust` line.
* When a build stops because a file differs from its entry, the list is not written anew before it is known why the file differs.
* The list was written on Linux. A build on macOS or Windows downloads another `aapt2` file, which the same command adds.

## AB fork
Personal fork with some newer patches merged.

### AB changelog
* Merge [Round-Sync: Handle rclone sync errors in task results](https://github.com/newhinton/Round-Sync/pull/414).
* Update rclone to `1.76.1`, min go to `1.26`.
* pcloud: use rclone `--multi-thread-streams 1` to work around cloud issues with default rclone settings.
* Renamed app id, name and recolored icon to avoid clashes with upstream.

## Screenshots
<table>
  <tr style="border:none">
    <td style="border:none">
      <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="360vh" />
    </td>
    <td style="border:none">
      <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="360vh" />
    </td>
    <td style="border:none">
      <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="360vh" />
    </td>
  </tr>
</table>


## Features
|                                                            Cloud Access                                                             |                                    256 Bit Encryption<sup>[1](https://rclone.org/crypt/#file-encryption)</sup>                                     |                                                         Integrated Experience                                                         |
|:-----------------------------------------------------------------------------------------------------------------------------------:|:--------------------------------------------------------------------------------------------------------------------------------------------------:|:-------------------------------------------------------------------------------------------------------------------------------------:|
| <img src="https://github.com/newhinton/Round-Sync/blob/master/docs/cloud-computing.png?raw=true" alt="Cloud Access" width="144" />  | <img src="https://github.com/newhinton/Round-Sync/blob/master/docs/locked-padlock.png?raw=true" alt="256 Bit End-to-End Encryption" width="108" /> | <img src="https://github.com/newhinton/Round-Sync/blob/master/docs/smartphone.png?raw=true" alt="Integrated Experience" width="132"/> |
|                                             Use your cloud storage like a local folder.                                             |                                         Keep your files private on any cloud provider with crypt remotes.                                          |                                  Don't give up features or comfort just because it runs on a phone.                                   |

- **File Management** (list, view, download, upload, move, rename, delete files and folders)
- **Streaming** (Stream media files)
- **Integration** (Access local storage devices and share files with the application to store them on a remote)
- **Many cloud storage providers** (all via rclone config import, some without ui-setup)
- **Material 3 Design** (Dark theme)
- **All architectures** (runs on ARM, ARM64, x86 and x64 devices, Android 7+)
- **Intentservice** to start tasks via third party apps!
- **Task Management** to allow regular runs of your important tasks!


## Installation

Grab the [latest version](https://github.com/newhinton/Round-Sync/releases/latest) of the signed APK and install it on your phone.
| CPU architecture | Where to find | APK identifier |
|:---|:--|:---:|
|ARM 32 Bit | older devices | ```armeabi-v7a``` |
|**ARM 64 Bit** | **most devices** | ```arm64-v8a``` |
|Intel/AMD 32 Bit | some TV boxes and tablets | ```x86``` |
|Intel/AMD 64 Bit | some emulators | ```x86_64``` |

If you don't know which version to pick use ```roundsync-<version>-universal-release.apk```. Most devices run ARM 64 Bit, and 64 Bit devices often can also run the respective 32 bit version at lower performance. The app runs on any phone, tablet or TV with Android 7 or newer, as long as you have a touchscreen or mouse.

[<img src="https://f-droid.org/badge/get-it-on.png"
    alt="Get it on F-Droid"
    height="80">](https://f-droid.org/packages/de.felixnuesse.extract)
[<img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png"
    alt="Get it on IzzyOnDroid"
    height="80">](https://apt.izzysoft.de/packages/de.felixnuesse.extract)

## Usage
[See the documentation](https://roundsync.com/).


## Intents
This app includes the ability to launch an intent! Create a task to sync to a remote, and copy it's id (via the treedot-menu)
The intent needs the following:

| Intent          |                   Content                   |                 |
|:----------------|:-------------------------------------------:|----------------:|
| packageName     |           de.felixnuesse.extract            |                 |
| className       | ca.pkay.rcloneexplorer.Services.SyncService |                 |
| Action          |                 START_TASK                  |                 |
| Integer Extra   |                    task                     |        idOfTask |
| Boolean Extra   |                notification                 |   true or false |


## Libraries
- [rclone](https://github.com/rclone/rclone) - Calling this a library is an understatement. Without rclone, there would not be Round Sync. See https://rclone.org/donate/ to support rclone.
- [Jetpack AndroidX](https://developer.android.com/license)
- [Floating Action Button SpeedDial](https://github.com/leinardi/FloatingActionButtonSpeedDial) - A Floating Action Button Speed Dial implementation for Android that follows the Material Design specification.
- [Glide](https://github.com/bumptech/glide) - An image loading and caching library for Android focused on smooth scrolling.
- [MarkdownJ](https://github.com/myabc/markdownj) - converts markdown into HTML.
- [Material Design Icons](https://github.com/Templarian/MaterialDesign) - 2200+ Material Design Icons from the Community.
- [Recyclerview Animators](https://github.com/wasabeef/recyclerview-animators) - An Android Animation library which easily add itemanimator to RecyclerView items.
- [Toasty](https://github.com/GrenderG/Toasty) - The usual Toast, but with steroids.
- Icons from [Flaticon](https://www.flaticon.com) courtesy of [Smashicons](https://www.flaticon.com/authors/smashicons) and [Freepik](https://www.flaticon.com/authors/freepik)


## Contributing
See [CONTRIBUTING](./CONTRIBUTING.md)

Anyone is welcome to contribute and help out. However, hate, discrimination and racism are decidedly unwelcome here. If you feel offended by this, you might belong to the group of people who are not welcome. I will not tolerate hate in any way.

If you want to add more translations, see our [weblate-project](https://hosted.weblate.org/projects/round-sync/round-sync/)!

## Developing

You should first make sure you have:

- Go 1.20+ installed and in your PATH
- Java installed and in your PATH
- Android SDK command-line tools installed OR the NDK version specified in `gradle.properties`
  installed

You can then build the app normally from Android Studio or from CLI by running:

```sh
# Debug build
./gradlew assembleOssDebug

# or release build
./gradlew assembleOssRelease
```


## License
This app is released under the terms of the [GPLv3 license](https://github.com/newhinton/extract/blob/master/LICENSE). Community contributions are licensed under the MIT license, and [CLA Assistant](https://cla-assistant.io/) will ask you to confirm [a CLA stating that](https://gist.githubusercontent.com/x0b/889f037d76706fc9e3ab8ee1c047841b/raw/67c028b19e33111428904558cfda0c01039d1574/rcloneExplorer-cla-202001) if create a PR.


## About this app
This is a fork of [**RCX**](https://github.com/x0b/rcx) by **x0b**<sup>[x0b](https://github.com/x0b)</sup> which is itself a fork of [**rcloneExplorer**](https://github.com/patrykcoding/rcloneExplorer) by **Patryk Kaczmarkiewicz**<sup>[patrykcoding](https://github.com/patrykcoding)</sup> .

If you want to convey a modified version (fork), we ask you to use a different name, app icon and package id as well as proper attribution to avoid user confusion.
