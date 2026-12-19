# Photos for Google TV

A Google Photos client for Android TV and Google TV devices running Android 14 or later, built with
Jetpack Compose for TV (Material 3). It's developed and tested on the Google TV Streamer, and draws
photos at the TV's native resolution, 4K included. It's an unofficial, personal project, not affiliated with or
endorsed by Google, and it relies on private Google endpoints (see
[How it talks to Google Photos](#how-it-talks-to-google-photos)).

## About this fork

This is a fork of [jjmluz/photos-tv](https://github.com/jjmluz/photos-tv), which did all the hard
work; everything below is the original README, adjusted where this fork differs. What's different:

- **Russian**: both apps are translated into Russian.
- **Phones before Android 17**: the phone app no longer asks for the local network permission on
  Android versions that don't have it. There the request was refused outright, and sign-in ended
  before the QR code could be scanned.
- **No games provider**: the content provider that let other apps on the TV read People and photos
  is removed. The TV app exports nothing to other apps.
- **Region**: the sign-in requests send the region set on the TV instead of a fixed one.
- **A new look**: a deep navy palette with a mint frame for the remote's focus, larger tiles (four
  a row) and the month on screen as a heading over Photos.
- **Home**: the app opens on a showcase that fills the screen with one album after another, with
  buttons to play it as a slideshow or open it. Under it are rows: this day in earlier years,
  albums, people, favorites and the latest photos.
- **Favorites**: a section with the photos and videos marked as favorites in Google Photos. The
  app still only reads the library; it can't mark or unmark one.
- **Photo frame**: a screensaver that turns the idle TV into a photo frame, with photos from your
  albums, a clock and a caption (see [Photo frame](#photo-frame)).
- **Search**: say or type what to look for, and Google Photos finds it as its own search box
  would; albums named like the search show above the photos.

It's tested on a TCL TV running Android TV 14, signed in from a phone on Android 15. Signed APKs
of both apps are on the [Releases](https://github.com/StasEdward/GooglePhotoTV/releases) page once a
version is published; until then, build them as described under [Build](#build).

| | |
| --- | --- |
| ![Home, with an album on the showcase](docs/screenshots/home.jpg) | ![Photos timeline, grouped by day](docs/screenshots/photos.jpg) |
| **Home**: an album on the showcase, rows under it | **Photos**: the whole library, grouped by day |
| ![Jumping to a month from the timeline panel](docs/screenshots/timeline.jpg) | ![Albums](docs/screenshots/albums.jpg) |
| **Timeline**: jump to any month or year | **Albums**: owned and shared |
| ![Favorites](docs/screenshots/favorites.jpg) | ![People](docs/screenshots/people.jpg) |
| **Favorites**: as marked in Google Photos | **People**: the faces Google Photos recognised |
| ![Search results, with an album above the photos](docs/screenshots/search.jpg) | ![Viewer with the date and place](docs/screenshots/viewer.jpg) |
| **Search**: by voice or keyboard | **Viewer**: full screen, with the date and place |
| ![Zoomed in, with the miniature](docs/screenshots/zoom.jpg) | ![Slideshow menu](docs/screenshots/slideshow.jpg) |
| **Zoom**: 2× and 5×, sharp from the original | **Slideshow**: duration, mode and music |
| ![Photo frame with the clock and a caption](docs/screenshots/frame.jpg) | ![QR code for the phone](docs/screenshots/sign-in.jpg) |
| **Photo frame**: the TV's screensaver | **Sign in**: scan the QR code with the phone app |

<sub>Screenshots from the emulator's demo library, with images from picsum.photos.</sub>

- **Languages**: English, Portuguese (European), Spanish, French, German and Russian, picked from the TV's
  system language (or the app's own language setting, where Android offers one); any other language
  gets English. Dates, month names and the video player's controls follow the same language. The
  phone app does the same with the phone's language
- **Sections**: Home, Photos, Albums, Favorites, People and Search (the magnifier) along the top,
  with a clock; left and right along them switch page
- **Search**: **Speak** listens and searches for what it heard; the words next to it open the
  keyboard, with the last search selected so that typing replaces it. The keyboard's search key
  searches; Back, or Up/Down, leaves without searching; searching for nothing ends the search.
  The search goes to Google Photos as said or typed, in any language: things, places, dates.
  Under the line are the searches made lately on this TV (the last eight, kept on the TV per
  account; **Clear** after them forgets them all), the albums whose name has the words in it,
  and the photos found. Listening is done by Google's speech recognition, in a window of its own.
  Where two apps on the TV offer to listen the app picks one itself: Android TV's own voice
  search shows what it heard but doesn't hand it back to the app that asked, so it is used only
  when there is nothing else. A TV with nothing to listen with has no **Speak** button
- **Account**: your Google account picture at the top right, past the tabs; select it to see the
  account, switch to another account signed in on the TV, add one ("Add another account", which
  shows the QR code for the phone again; Back cancels) or sign out. Signing out removes only the
  account showing, and the next one takes its place
- **Back**: on a list, moves focus back to its first item (the newest photo, the first album or
  person); pressed again there, it goes to Home. On Home it goes from the rows to the showcase,
  and from the showcase it exits the app. An album, person or photo opened from Home returns to
  the card or button it was opened from. An album found by a search
  returns to that search, and from the search Back goes to its first result, then to Home
- **Photos**: your whole library as a timeline, grouped by day, newest first
- **Timeline**: on Photos, moving right past the last column opens a list of years and months
  (a side menu). Up/down pick a month, OK jumps there; the grid then fills in
  newer photos as you scroll up. Moving right again reaches a column of years: up/down move
  between years, OK jumps to that year's newest month, left returns to its months. The month list takes one small request per month with photos
  on first use, and is cached after that.
- **Albums**: your albums (owned and shared), and the photos in each one
- **People**: the people (and pets) Google Photos recognised, as round faces with their name and
  number of photos; open one to see their photos by day
- **Viewer**: full-screen at the TV's native resolution. The app's window is 1080p even on a 4K
  TV (the system scales it up), so a photo first shows at 1080p, which arrives almost at once,
  then fades to its 4K version, drawn in a surface of its own that the TV shows unscaled. The
  photos either side are prepared in the background, so ◀ ▶ land on sharp photos, and a photo
  you rest on in the grid is fetched ahead of opening it. Videos stream over Google's adaptive HLS
  (starts fast, steps up to 1080p, which is the most Google Photos streams), with the 1080p/720p
  files and then the original upload as fallbacks. 4K originals can't be streamed: their server
  ignores byte-range requests. ◀ ▶ to browse, ▲ ▼ to show the date and place (when Google
  Photos has one), OK to play a video, Back to return to the grid.
- **Zoom**: OK on a photo zooms to 2×, again to 5×, and a third time back to the whole photo.
  Zoomed in, the d-pad moves around it (in smaller steps while held), and the bottom right shows
  the whole photo in miniature with the part on screen outlined. The zoomed view is drawn from the
  original photo, downloaded on the first zoom and decoded only a screen's worth at a time, so it
  stays sharp at 5×; until that arrives, and briefly past its edges while moving, it shows the
  photo scaled up. Back returns to the whole photo; holding OK still opens the slideshow menu.
  Videos don't zoom
- **Video**: while a video plays, a progress bar shows the time played and the length; ◀ ▶ (or rewind/fast
  forward) jump 10 s, 30 s while held, OK or play/pause pauses, and Back stops it
- **Slideshow**: in the viewer, hold OK (or press the menu key) on a photo for a panel with
  "Start slideshow", how long each photo shows (3 to 30 s), the mode and the background music. Play/pause
  on a photo starts it too. The slideshow shows photos only, skipping videos, and can't start from
  one. OK or play/pause pauses it, ◀ ▶ step between photos, Back ends it on the photo showing.
  Leaving the app pauses it. The settings are kept between launches. The next three photos are
  downloaded ahead, and a photo stays on screen until the next is ready: in 4K, or at 1080p after
  3 s more, with a photo that won't load within 15 s passed over. "Mode" picks Static (one
  photo after another) or Dynamic: each photo dissolves into the next over 0.7 s and slowly zooms
  in or out (by 8%, alternating), drawn into the 4K layer frame by frame; a photo whose 4K version
  isn't ready yet moves at 1080p until it is
- **Music**: "Calm" and "Upbeat" stream popular instrumental tracks with those tags from
  [Jamendo](https://www.jamendo.com) (Creative Commons music), shuffled, fading in and out with the
  slideshow; the track and its artist show for a few seconds when it starts. With the music off,
  music already playing in another app (say Spotify) carries on under the slideshow

The TV keeps each account's master token (encrypted), its recent searches and the photo frame's
place in its albums, the slideshow settings, the timeline's month list and Coil's image cache (up
to 768 MB on disk). Signing out deletes that account's token, its recent searches and the photo
frame's place, and clears the image cache. The app only reads the library: it changes nothing in
Google Photos.

## Photo frame

The app comes with a screensaver. On it, a photo fills the screen for 15 seconds, slowly zooming,
then dissolves into the next; the time and today's date are at the bottom left, and at the bottom
right the album the photo is from, the day it was taken and, when Google Photos knows it, where.

- **Which photos**: only photos from your albums, an album at a time in a shuffled order (up to 20
  photos from each), so that what shows is what you chose to keep together, not the screenshots and
  documents the library also holds. Where it got to is remembered, so the next time starts with
  other albums. A library without albums shows photos from a month picked at random.
- **Nothing to show** (not signed in, no network): just the clock, on a dark background, moving
  once a minute; it tries again every five minutes.
- **By hand**: select your picture at the top right and choose **Photo frame**. Any key closes it.
- **As the TV's screensaver**: the app can't make itself the screensaver; tell the TV from a
  computer, with the TV connected as in [Install on your TV](#install-on-your-tv):

```bash
adb shell settings put secure screensaver_components com.jjmluz.photostv/com.jjmluz.photostv.FrameDream
```

  To go back to the TV's own screensaver:

```bash
adb shell settings delete secure screensaver_components
```

When the screensaver starts and when the screen goes dark after it are the TV's own settings (its
screensaver and energy-saving options); the app doesn't change them. Any key ends the screensaver.
It doesn't start over an app that is playing video: such an app keeps the screen on, and the TV
respects that for any screensaver.

**On a TCL TV** the screensaver also needs the app to be allowed to start by itself. TCL's firmware
has an auto-start manager that otherwise refuses to let the system wake a third-party app: the TV
then only dims its screen where the screensaver should be, and the system log says `forbid bind
service … FrameDream`. Allow it from the computer, or in the TV's Safety Guard app:

```bash
adb shell appops set com.jjmluz.photostv AUTO_START allow
```

There is no command that starts the screensaver for a look (the usual one needs root, and the
system's own shortcut does nothing on this TV): leave the TV idle on its home screen, 10 minutes
by default, or use **Photo frame** in the app.

It asks Google Photos for little: a request for each album it shows (one every few minutes) and,
for the place, one for each photo. If Google asks it to slow down, it stops asking for places and
keeps quiet for five minutes.

## How it talks to Google Photos

In March 2025 Google removed library-wide read access from the public Photos Library API. Third-party
apps can now only see photos they uploaded themselves, or photos picked one session at a time with the
Picker API. So this app uses the same private `batchexecute` RPC endpoint that photos.google.com uses
(RPC ids from [Google Photos Toolkit](https://github.com/xob0t/Google-Photos-Toolkit)):

| Feature | RPC |
| --- | --- |
| Timeline | `lcxiM` |
| Albums | `Z5xsfc` |
| Album contents | `snAcKc` |
| People | `yQelMe` with `[pageToken, null, null, [[1, null, 1]]]` |
| A person's photos | `EzkLib` (search) with `["", [[1, personId, 0, 0]], pageToken]` |
| Favorites | `EzkLib` with `["Favorites", [[5, "8", 0, 9]], pageToken]` |
| Search | `EzkLib` with `[query, null, pageToken]` |
| Where a photo was taken | `fDcn4b` |

Favorites and search are this fork's. The favorites request answers one page and refuses the next,
which the app takes as the end of the list; a search pages on normally. When Google refuses a
request for being asked too much, the app waits (5 seconds, then 10) and after a third refusal
shows the error instead of asking on.

Signing in is done from a phone. Google blocks every route on the TV itself for a third-party app:
its normal sign-in page refuses WebViews, and the device sign-in flow requires a Play Services
attestation (`MissingDroidguard`) that only Google's own apps can produce. The one page it does allow
in a WebView is `accounts.google.com/EmbeddedSetup`, the sign-in of Android's setup wizard. The phone
app shows it and sends the one-time `oauth_token` it leaves to the TV, which trades it for an Android
master token (the flow of [gpsoauth](https://github.com/simon-weber/gpsoauth)). From the master
token the TV makes its own web session whenever it needs one: OAuthLogin access token → uberauth →
`MergeSession`, as Chrome on Android does.

**Caveats:** the endpoint is undocumented and against Google's ToS for third-party clients. It can
change without notice. If it does, `data/PhotosApi.kt` is the only file that should need updating.
The sign-in endpoints are just as unofficial, and `data/GoogleAccount.kt` is where they live. The
master token gives full access to the Google account until you change its password or remove the
device in your account's security settings; the TV keeps it encrypted with a key in the Android
Keystore, and signing out deletes it. Each account added keeps its own master token; the web session
belongs to one account at a time, so switching makes a new one from that account's token.

## Build

You need Android Studio (its bundled JDK 21) and SDK platform 37.

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:assembleRelease
```

Android Studio itself isn't required: a JDK 17 or later and the Android SDK (with `ANDROID_HOME`
pointing at it) are enough. On Windows, from the repository folder, this builds both apps:

```powershell
.\gradlew.bat :app:assembleRelease :phone:assembleRelease
```

The APKs land in `app\build\outputs\apk\release\` and `phone\build\outputs\apk\release\`.

The release build is minified. It's signed with the key named in `local.properties`, or with the
debug key when there's none, which only installs over builds from the same machine:

```properties
release.storeFile=/absolute/path/to/release.keystore
release.storePassword=<password>
release.keyAlias=<alias>
release.keyPassword=<password>
```

Lint and the unit tests (no device needed):

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew lintDebug testDebugUnitTest
```

GitHub Actions runs both on every push to `main` and on every pull request, on JDK 21.

### Releases

The **Release** workflow tests and builds both apps, signs them with the release key and publishes
them on the repository's Releases page: `photos-tv-<version>.apk` for the TV,
`photos-tv-phone-<version>.apk` for the phone, and their checksums. Start it under **Actions →
Release → Run workflow** on `main` with a version like `1.2.3`, which also creates the tag, or push
a tag like `v1.2.3`.

It needs a signing key, made once. Keep the file and its password somewhere safe, outside the
repository: updates install only over a version signed with the same key. The name must stay
`CN=Photos TV`, which the workflow checks. In PowerShell, with the
[GitHub CLI](https://cli.github.com) signed in (two of the commands ask for the password):

```powershell
keytool -genkeypair -keystore "$HOME\photostv-release.keystore" -storetype PKCS12 -alias photostv -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Photos TV"
```

```powershell
gh secret set RELEASE_KEYSTORE_BASE64 --repo StasEdward/GooglePhotoTV --body ([Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\photostv-release.keystore")))
```

```powershell
gh secret set RELEASE_KEYSTORE_PASSWORD --repo StasEdward/GooglePhotoTV
```

```powershell
gh secret set RELEASE_KEY_ALIAS --repo StasEdward/GooglePhotoTV --body photostv
```

A `JAMENDO_CLIENT_ID` secret is optional; without it the released app has no slideshow music.

### Music and the emulator

The slideshow music needs a Jamendo API client id: register an app (free, non-commercial) at
[devportal.jamendo.com](https://devportal.jamendo.com) and add it to `local.properties`, which stays
out of git. Without it, the music options are shown but can't be picked.

```properties
jamendo.clientId=<your client id>
```

On an emulator (for example the Google TV AVD), the debug build skips sign-in and shows a made-up
library with images from picsum.photos, so the UI can be tried without a Google session
(`app/src/debug/.../Demo.kt`). There, the first search for `fail` fails, to show the error page
and its Retry. Release builds, and debug builds on a real TV, always use Google Photos.

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:installDebug
```

The phone app is a module of its own (Android 10 or later):

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :phone:assembleRelease
```

## Install on your TV

These steps are for Google TV (the menu names differ a little on other Android TV devices). Instead
of building, you can download the APKs from the
[Releases](https://github.com/StasEdward/GooglePhotoTV/releases) page, once a version is published, and
install the TV's with `adb install photos-tv-<version>.apk`. Over an app you built yourself it won't
install, as the two are signed with different keys: uninstall that one first, then sign in again and
repeat the [Photo frame](#photo-frame) commands.

On a TV connected by cable, **Wireless debugging** may switch itself back off. Turn on **USB
debugging** instead, connect with `adb connect <tv-ip>:5555`, and accept the prompt on the TV.

1. On the TV, go to **Settings → System → About** and press **Android TV OS build** 7 times to
   unlock developer options.
2. Go to **Settings → System → Developer options** and turn on **Wireless debugging**. Open it, choose
   **Pair device with pairing code**, and note the IP, port and code.
3. On the Mac:

```bash
adb pair <tv-ip>:<pairing-port>
```

```bash
adb connect <tv-ip>:<debug-port>
```

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:installRelease
```

The app shows up under **Apps** on the Google TV home screen as **Photos** (**Fotos** in Portuguese,
Spanish and German, **Фото** in Russian; the launcher banner still reads "Photos" in Russian).

Install the phone app the same way, with wireless debugging on the phone, or copy
`phone/build/outputs/apk/release/phone-release.apk` to it and open the file:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :phone:installRelease
```

It shows up as **Photos TV** (**Fotos TV** in Portuguese, Spanish and German, **Фото ТВ** in Russian).

## Sign in

1. Open the Photos app on the TV. Its sign-in screen shows a QR code.
2. On the phone, open **Photos TV**, choose **Scan QR code** and scan it. The first time, allow the
   app to find devices on the local network.
3. Sign in to your Google account on the page that opens, and accept Google's terms if asked.
4. The phone says **Signed in** and the TV opens your library.

The phone and the TV must be on the same network, with the Photos app open on the TV. Nothing stays on
the phone: it clears its cookies once the TV has answered. The TV makes a new web session by itself
whenever Google ends the current one, so you only sign in again after signing out (select your
picture at the top right, or press Back on the error screen) or if the master token is revoked.

The token travels encrypted (AES-GCM, with a key derived from the pairing code in the QR code), and
the TV refuses anything that doesn't decrypt with its code, is older than 10 minutes, or repeats an
earlier request.

## License

[MIT](LICENSE). The launcher banner's text is drawn from Roboto (Apache 2.0); slideshow music comes from
Jamendo under each track's own Creative Commons license and isn't part of this repository.
