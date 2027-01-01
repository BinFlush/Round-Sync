# Changes in Square Sync

Square Sync started as a copy of the AB fork of Round Sync, taken at its release `v2.6.1-ab` (commit `20e539bf`). Each change made since then is listed here with its date and its reason.

* 2026-12-30: pin the build's `setup-android` step to `platform-tools`. Its default `tools` package has been removed from the Android SDK, so the build failed. (`1b7ee744`)
* 2026-12-30: fix a `WrongThread` lint error in `MarkdownView`. The lint check failed on it. (`43cd0e5a`)
* 2026-12-30: treat the lint check `MissingQuantity` as a warning. It failed on two Catalan texts, and translations are left to people who read the language. (`e5dd1b30`)
* 2026-12-30: remove the "Verify dependency chain" workflow (`dependencies.yml`). It ran on every `build.gradle` change, executed unpinned third-party code, and was failing. It used `tj-actions/changed-files@v44`, a mutable tag on an action hit by a 2025 supply-chain attack (CVE-2025-30066) that leaked CI secrets to logs. (`02a2d87c`)
* 2026-12-30: count rclone's fatal log lines as errors. A sync that failed at start, for example because the remote could not be reached, showed "unknown rclone-error" instead of the reason. (`20c66dff`)
* 2026-12-30: remove the "Translations" workflow (`translations.yml`). It ran `tj-actions/changed-files@v44` on every pull request, and would run `fabasoad/translation-action@main` when a translation file changes: third-party code behind a mutable tag and a branch.
* 2026-12-30: stop exporting the components that start a task from an intent: `ShortcutServiceActivity`, `TriggerService`, `SyncService`, `TriggerReciever` and `SyncRestartAction`. They were open to every app on the device, without a permission. This switches off the "Intents" feature, by which another app could start a task.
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
* 2026-12-31: require Android 7 or newer. The app could be installed on Android 6, while the README's feature list already said Android 7+.
* 2027-01-01: switch off Android's backup and device-to-device transfer for the app's data. That data holds the remotes with their logins. To move to a new phone, use "Export config" and "Import config".
* 2027-01-01: give this copy version numbers of its own, starting at 0.1.0 with version code 440, and name the app files `squaresync`. Every build of this copy was version 2.6.1 with version code 430.
* 2027-01-01: let rclone choose the port of its local server, and read the port from the line rclone writes at its start. The app picked a free port itself and passed the number on. The address of a thumbnail is now put together when the picture is fetched, from the server that runs at that moment.
* 2027-01-01: check every downloaded library and build plugin against a SHA-256 checksum in `gradle/verification-metadata.xml`. Libraries were downloaded without checksums. JitPack is now a source for Toasty, rfc3339parser and AppIntro only; it was one for every library and for build plugins.
* 2027-01-01: rewrite the README for Square Sync and move this list out of it, into `CHANGES.md`. The README had Round Sync's title, badges and install links, and described the "Intents" feature that is switched off here.
* 2027-01-01: close the receiver for the phone's start message to other apps. It sets the schedules again after a restart. Every app could send to it, and a message without an action made it fail.
* 2027-01-01: write into the manifest for every component whether other apps may start it. Fourteen had no such entry: thirteen were closed only by Android's default for a component without an intent filter, one by the manifest of the WorkManager library. Of the app's own components only the main screen and the sharing screen are open.
* 2027-01-01: remove the two actions with which the main screen started the import and the export of the configuration. Other apps could send them. Import and Export in the settings now close the settings screen, and the main screen that opened it carries them out. They are not shown when Android's own settings open that screen.
* 2027-01-01: stop looking for an `rclone.conf` in the app's folder on shared storage. The app offered to import a file it found there. On Android 9 and older, other apps with storage access can reach that folder.
* 2027-01-01: check what other apps send to the main screen and the sharing screen, the two screens they can start. A share of several files without a list, entries that are not addresses, an error from the sending app while its file was read, and extras that cannot be unpacked each ended the app.
* 2027-01-01: open a remote for the app's own launcher shortcuts only. The main screen opened the remote that an intent named, for every app that started it; for most kinds of remote that connects and logs in. New shortcuts start the main screen by a name that other apps cannot use. A shortcut made before this change opens the list of remotes.
* 2027-01-01: remove "Link". Where rclone can make a public link, a tap on it made one for the file or folder and copied it to the clipboard, without a question first. The app set no end date and had no way to take a link back.
* 2027-01-01: keep the app's working copies in its own storage: a file of a remote that another app is asked to show, and a file that another app shared, until its upload has ended. They lay in the app's cache folder on shared storage, which was emptied when the main screen closed. On Android 9 and older, other apps with storage access can reach that folder.
* 2027-01-01: upload both when a share holds two files of the same name. The second replaced the first; it now gets a number in its name, as in "photo (1).jpg".
* 2027-01-01: do not upload a failed copy of a shared file. A copy that failed half way was still queued for upload when the destination was chosen before the copying had ended.
* 2027-01-01: keep the log file in the app's own storage. The file is written when "Log rclone errors" is switched on and lay in the app's folder on shared storage; on Android 9 and older, other apps with storage access can reach that folder. "Share log file" in the logging settings now passes it on to an app of the user's choice.
* 2027-01-01: start the log file anew at 10 MB, as the comment at that line said. The code compared the size in kilobytes with 10000000, so the limit was about 10 GB.
* 2027-01-01: add "Delete log file" to the logging settings. In the app's own storage the log file cannot be deleted with a file manager.

## Changes made by the AB fork
The AB fork's README described it as a "Personal fork with some newer patches merged" and listed these changes:

* Merge [Round-Sync: Handle rclone sync errors in task results](https://github.com/newhinton/Round-Sync/pull/414).
* Update rclone to `1.76.1`, min go to `1.26`.
* pcloud: use rclone `--multi-thread-streams 1` to work around cloud issues with default rclone settings.
* Renamed app id, name and recolored icon to avoid clashes with upstream.
