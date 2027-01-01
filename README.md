<h1 align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" alt="" width="96" /><br />
  Square Sync
</h1>

<p align="center">
  An Android cloud file manager, powered by rclone.<br />
  A security-hardened version of <a href="https://github.com/newhinton/Round-Sync">Round Sync</a>.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg" alt="license: GPL v3" /></a>
  <a href="https://github.com/BinFlush/Round-Sync/actions/workflows/lint.yml"><img src="https://github.com/BinFlush/Round-Sync/actions/workflows/lint.yml/badge.svg" alt="Android Lint" /></a>
</p>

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
| Cloud Access | 256 Bit Encryption<sup>[1](https://rclone.org/crypt/#file-encryption)</sup> | Integrated Experience |
|:---:|:---:|:---:|
| <img src="docs/cloud-computing.png" alt="Cloud Access" width="144" /> | <img src="docs/locked-padlock.png" alt="256 Bit End-to-End Encryption" width="108" /> | <img src="docs/smartphone.png" alt="Integrated Experience" width="132"/> |
| Use your cloud storage like a local folder. | Keep your files private on any cloud provider with crypt remotes. | Don't give up features or comfort just because it runs on a phone. |

- **File Management** (list, view, download, upload, move, rename, delete files and folders)
- **Streaming** (Stream media files)
- **Integration** (Access local storage devices and share files with the application to store them on a remote)
- **Many cloud storage providers** (all via rclone config import, some without ui-setup)
- **Material 3 Design** (Dark theme)
- **Task Management** to allow regular runs of your important tasks!
- **Android 7+** (signed builds are made for ARM64; a build from source also covers ARM, x86 and x64)


## Installation
Square Sync has no published release yet. Until it has one, build the app from source as described under [Developing](#developing).

The app files made by this repository's "Release" workflow are signed with the certificate named in [SECURITY.md](SECURITY.md).


## Usage
Round Sync's documentation at [roundsync.com](https://roundsync.com/) describes how the app is used. What Square Sync removed or changed is listed in [CHANGES.md](CHANGES.md).


## Security
Please report security issues privately, as [SECURITY.md](SECURITY.md) describes.


## Libraries
- [rclone](https://github.com/rclone/rclone) - Calling this a library is an understatement. Without rclone, there would not be Square Sync. See https://rclone.org/donate/ to support rclone.
- [Jetpack AndroidX](https://developer.android.com/license)
- [Floating Action Button SpeedDial](https://github.com/leinardi/FloatingActionButtonSpeedDial) - A Floating Action Button Speed Dial implementation for Android that follows the Material Design specification.
- [Glide](https://github.com/bumptech/glide) - An image loading and caching library for Android focused on smooth scrolling.
- [MarkdownJ](https://github.com/myabc/markdownj) - converts markdown into HTML.
- [Material Design Icons](https://github.com/Templarian/MaterialDesign) - 2200+ Material Design Icons from the Community.
- [Recyclerview Animators](https://github.com/wasabeef/recyclerview-animators) - An Android Animation library which easily add itemanimator to RecyclerView items.
- [Toasty](https://github.com/GrenderG/Toasty) - The usual Toast, but with steroids.
- Icons from [Flaticon](https://www.flaticon.com) courtesy of [Smashicons](https://www.flaticon.com/authors/smashicons) and [Freepik](https://www.flaticon.com/authors/freepik)


## Developing

You should first make sure you have:

- Go installed and in your PATH, in the version named in `gradle.properties`
- Java 17 or newer installed and in your PATH
- the Android SDK, with `ANDROID_HOME` set or `sdk.dir` in `local.properties`, and either its command-line tools or the NDK version named in `gradle.properties`

You can then build the app from the command line by running:

```sh
# Debug build
./gradlew assembleOssDebug

# or release build
./gradlew assembleOssRelease
```

The release build is not signed. The "Release" workflow signs it in a job of its own.

### Version numbers
Square Sync counts its own versions, apart from Round Sync's.

* The name has three numbers, such as `0.1.0`. The middle one goes up when a release removes or changes something, the last one for fixes and library updates. While the first number is 0, anything may still change.
* The version code goes up by 10 with every release and is never used twice. Its last digit tells the processor type of an app file.
* A release is one commit that changes the two numbers in `app/build.gradle`. The tag `v` plus the name marks that commit.

### Library checksums
`gradle/verification-metadata.xml` lists SHA-256 checksums of the libraries and build plugins that Gradle downloads for a build. Gradle stops the build when one of them is not in the list or differs from its entry.

* After a library or a build plugin gets a new version, the new entries are added with `./gradlew --write-verification-metadata sha256 assembleOssDebug assembleOssRelease lint testOssDebugUnitTest -x :rclone:buildAll`.
* That command checks nothing. It adds entries and removes none, and a file that differs from its entry gets a second checksum there, marked `also-trust`. So the difference is read before it is committed. It holds new entries for the changed versions and nothing else: no changed checksum and no `also-trust` line.
* When a build stops because a file differs from its entry, the list is not written anew before it is known why the file differs.
* The list was written on Linux. A build on macOS or Windows downloads another `aapt2` file, which the same command adds.


## License
This app is released under the terms of the [GPLv3 license](LICENSE). The MIT license of rcloneExplorer is kept in [LICENSE_rcloneExplorer-1.7.4](LICENSE_rcloneExplorer-1.7.4). RCX and Round Sync state that community contributions to them are licensed under the MIT license, under [a CLA](https://gist.githubusercontent.com/x0b/889f037d76706fc9e3ab8ee1c047841b/raw/67c028b19e33111428904558cfda0c01039d1574/rcloneExplorer-cla-202001).


## About this app
Square Sync is a security-hardened fork of [**Round Sync**](https://github.com/newhinton/Round-Sync) by **Felix Nüsse**<sup>[newhinton](https://github.com/newhinton)</sup>. It removes unnecessary things that create an attack surface, and hardens what remains. Every change is listed in [CHANGES.md](CHANGES.md) with its date and its reason, from the first on 30 December 2026.

It starts from the [**AB fork**](https://github.com/alexheretic/Round-Sync) of Round Sync by **Alex Butler**<sup>[alexheretic](https://github.com/alexheretic)</sup>, at its release `v2.6.1-ab`. Round Sync is a fork of [**RCX**](https://github.com/x0b/rcx) by **x0b**<sup>[x0b](https://github.com/x0b)</sup> which is itself a fork of [**rcloneExplorer**](https://github.com/patrykcoding/rcloneExplorer) by **Patryk Kaczmarkiewicz**<sup>[patrykcoding](https://github.com/patrykcoding)</sup>.

If you want to convey a modified version (fork), we ask you to use a different name, app icon and package id as well as proper attribution to avoid user confusion.
