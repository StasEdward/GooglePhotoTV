# Photo-Frame Screensaver — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn the idle TV into a photo frame: a system screensaver that shows photos from the customer's albums with a clock, the date and a caption, plus a way to open the same frame by hand from the app.

**Architecture:** The frame is a plain Android `View` driven by a small controller; a `DreamService` (the screensaver) and an `Activity` (the manual start) both host it. What to show comes from `FrameSource`, pure logic over `PhotosApi` with a persisted queue of albums, unit-tested against a fake API. Nothing here uses Compose: a dream is not an activity, and the frame must not depend on a lifecycle it does not have.

**Tech Stack:** Kotlin, Android framework views and animators, `android.service.dreams.DreamService`, Coil 3 (the app's `ImageLoader`), kotlinx-coroutines, JUnit 4 with `kotlinx-coroutines-test`.

**Spec:** `docs/superpowers/specs/2026-12-19-photo-frame-design.md` (Russian). The look is the "Фоторамка" screen of the mockup `.superpowers/brainstorm/1452-1797687520/content/nav-variants.html`.

## Global Constraints

- The app only reads the library. No new request types: `albums`, `albumItems`, `timelineAt`, `timeline`, `location` only.
- Requests go one at a time, at least 700 ms apart. Steady state: one list request per several minutes, plus at most one `location` request per frame. Do not change `PhotosApi.rpc`'s own retries.
- After a `RateLimitedException`: no request of any kind for 5 minutes, and no `location` request for the rest of that run of the frame.
- Timings: 15 s per photo, 1 s cross-fade, 8 % zoom alternating in and out, at most 20 photos from one album, a photo that has not loaded within 20 s is skipped, 5 minutes between attempts when there is nothing to show, album list re-read at most every 6 hours.
- At most two screen-sized bitmaps alive at once (the one showing and the next). Images are requested at 1920×1080.
- The frame never crashes the host: every failure ends in the clock-only state.
- Nothing stays put for more than one photo: the clock block and the caption block each shift by a few dp, at random, within their corner, on every photo; in the clock-only state the clock moves once a minute.
- Canvas 960×540 dp (1920×1080 px, density 320). Mockup pixels ÷ 2 = dp. Colors from `ui/theme/Theme.kt`: background `#0D1028`.
- New strings in all six languages (`values`, `-pt`, `-es`, `-fr`, `-de`, `-ru`).
- The TV's screensaver setting is changed only for a check and restored right after: `settings put secure screensaver_components com.jjmluz.photostv/com.jjmluz.photostv.FrameDream` … `settings delete secure screensaver_components`. Leaving ours assigned is the last step and needs the customer's yes.
- The TV (`10.100.102.120:5555`) is shared: before taking the screen, check `dumpsys activity activities | grep topResumedActivity`; if another app is in front, wait and report.
- Work on a branch, one commit per task, no push, no tags. End each commit message with `Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>`.
- Checks for every task: `./gradlew.bat --no-daemon --console=plain testDebugUnitTest lintDebug :app:assembleRelease` ends with `BUILD SUCCESSFUL`.
- Emulator checks use the AVD `photostv_ui` and the debug APK (demo library); dreams do not start there, so the emulator checks the manual start only.

## Review Focus

1. **Signed out, or the session expired while the frame runs** — clock only, no crash, a new attempt 5 minutes later. (Task 2 test: a `NotSignedInException` from `albums` gives an empty batch.)
2. **An album that is all videos, or empty** — skipped without showing nothing; if every album is like that, the library fallback is used. (Task 2 tests.)
3. **Albums removed or renamed since the queue was saved** — unknown keys in the saved queue are dropped; a queue with none left is reshuffled. (Task 2 test.)
4. **Images that will not load** (no network, 403) — each is skipped after 20 s; after 5 skips in a row the frame goes clock-only and waits 5 minutes. (Task 3 step 6, emulator with the network off.)
5. **The dream is stopped mid-load or mid-animation** (a key press) — everything is cancelled, no bitmap is set on a detached view, no leak across repeated starts. (Task 4 step 4, start and stop it 5 times on the TV.)

---

### Task 1: Gate — does the TV run a screensaver from this app?

**Files:** none committed. The working tree holds an uncommitted throwaway: `app/src/main/java/com/jjmluz/photostv/FrameDream.kt` (shows the text "Photo frame test") and its `<service>` entry in `app/src/main/AndroidManifest.xml`. A release build with it is already installed on the TV.

- [ ] **Step 1: Wait for a free TV**, then assign the stub: `adb -s 10.100.102.120:5555 shell settings put secure screensaver_components com.jjmluz.photostv/com.jjmluz.photostv.FrameDream`.
- [ ] **Step 2: Start it** — `adb … shell am start -n com.android.systemui/.Somnambulator`. Expected within 5 s: `dumpsys dreams` names `com.jjmluz.photostv/.FrameDream` as the current dream and a screenshot shows "Photo frame test" on the navy background.
- [ ] **Step 3: Stop it** with `adb … shell input keyevent BACK`; `dumpsys dreams` shows no current dream.
- [ ] **Step 4: Restore** — `adb … shell settings delete secure screensaver_components`; `settings get secure screensaver_components` prints `null`.
- [ ] **Step 5: Verdict.** Passed → discard the throwaway (`git checkout -- app/src/main/AndroidManifest.xml`, delete the untracked `FrameDream.kt`) and go on. **Failed → stop and report**: the spec's fallback (a mode inside the app) is the customer's call.

### Task 2: What to show — `FrameSource`

**Files:**
- Create: `app/src/main/java/com/jjmluz/photostv/frame/FrameSource.kt`
- Test: `app/src/test/java/com/jjmluz/photostv/frame/FrameSourceTest.kt`

**Interfaces:**
- Produces:
  - `data class FramePhoto(val item: MediaItem, val albumTitle: String?)`
  - `interface FrameStore { var queue: List<String> }` — the album keys still to show, kept between runs; `class PrefsFrameStore(context: Context, account: String?) : FrameStore` over `SharedPreferences("frame")`, key `queue:<account>`.
  - `class FrameSource(api: PhotosApi, store: FrameStore, months: () -> List<YearMonth>, random: Random = Random.Default, now: () -> Long = System::currentTimeMillis)` with `suspend fun nextBatch(): List<FramePhoto>` — the photos to show next, in order; empty when nothing can be had. It throws `RateLimitedException` and nothing else: every other failure is an empty batch.
  - Constants in the file: `GAP_MS = 700L`, `ALBUM_PHOTOS = 20`, `LIBRARY_PHOTOS = 30`, `ALBUMS_TTL_MS = 6 * 60 * 60 * 1000L`.

- [ ] **Step 1: Write the failing tests** in `FrameSourceTest` (`runTest`; a `FakeApi : PhotosApi(OkHttpClient())` that overrides `albums`, `albumItems`, `timeline`, `timelineAt`, records each call with `testScheduler.currentTime`, and can be told to throw; a `MemoryStore : FrameStore`; `Random(1)`):

| Test | Given | Expect |
| --- | --- | --- |
| `a batch is one album's photos without its videos` | one album of 3 photos and 2 videos | 3 `FramePhoto`s, all with that album's title |
| `no more than twenty photos from an album` | an album whose first page has 50 photos | batch size 20 |
| `albums come round once each before any repeats` | albums A, B, C with photos | three `nextBatch()` calls give three different album titles; the fourth gives one of them again |
| `the queue of albums is kept between runs` | a store shared by two `FrameSource`s over albums A, B, C | one batch from the first, then one from the second: different albums |
| `saved albums that no longer exist are dropped` | store queue `["gone", "A"]`, albums A only | the batch is from A |
| `an album with nothing to show is skipped` | A is all videos, B has photos | the batch is from B |
| `without albums the library is used` | no albums, months `[2025-12]`, `timelineAt` answers 5 photos | 5 `FramePhoto`s with `albumTitle == null` |
| `without albums or months the newest photos are used` | no albums, no months, `timeline` answers 3 photos | 3 photos |
| `signed out gives nothing` | `albums` throws `NotSignedInException` | empty list |
| `a rate limit is passed on` | `albums` throws `RateLimitedException` | `nextBatch()` throws it |
| `requests are at least 700 ms apart` | two pages of albums, then an album | every pair of recorded call times differs by ≥ 700 |
| `the album list is read again only after six hours` | two batches 1 h apart, then one 7 h later (`now` injected) | `albums` called for page 1 once, then again |

- [ ] **Step 2: Run them, expect compile failures** — `./gradlew.bat --no-daemon :app:testDebugUnitTest --tests "*FrameSourceTest"`.
- [ ] **Step 3: Implement `FrameSource`.** All album pages are read with `GAP_MS` between requests and kept for `ALBUMS_TTL_MS`. The queue is the store's, minus keys that no longer exist; when it is empty it becomes all album keys shuffled. The next album is taken off the queue (the store is written at once), its first page read, videos dropped, the rest shuffled, `ALBUM_PHOTOS` taken; an album that yields nothing moves on to the next, at most once round all albums. With no albums at all: a random month from `months()`, `timelineAt` at a random moment within it, `LIBRARY_PHOTOS`, videos dropped, shuffled; with no months, `timeline(null)` the same way.
- [ ] **Step 4: Run the tests, expect all green; run the checks.**
- [ ] **Step 5: Commit** — `Photo frame: choose what to show`.

### Task 3: The frame itself, opened by hand

**Files:**
- Create: `frame/FrameCaption.kt`, `frame/FrameView.kt`, `frame/FrameController.kt`, `FrameActivity.kt` (all under `app/src/main/java/com/jjmluz/photostv/`)
- Modify: `ui/AccountMenu.kt`, `ui/TopBar.kt`, `app/src/main/AndroidManifest.xml`, the six `strings.xml`
- Test: `app/src/test/java/com/jjmluz/photostv/frame/FrameCaptionTest.kt`

**Interfaces:**
- Consumes: `FrameSource.nextBatch()`, `FramePhoto`, `PrefsFrameStore`.
- Produces:
  - `fun frameCaption(albumTitle: String?, takenOn: LocalDate, locale: Locale): String` — the album's title and the long date joined by " · "; only the date without a title.
  - `class FrameView(context: Context) : FrameLayout` with `fun showPhoto(bitmap: Bitmap, caption: String, place: String?)`, `fun setPlace(place: String?)`, `fun showClockOnly()`, `fun tick()` (re-reads the time; moves the clock when clock-only), `fun release()` (stops animations, drops bitmaps).
  - `class FrameController(context: Context, private val view: FrameView, private val scope: CoroutineScope)` with `fun start()` and `fun stop()`; it builds its own `FrameSource` from the app (`context.app.api`, `PrefsFrameStore(context, context.app.account.email)`, the months saved by `MonthIndex`).
  - `class FrameActivity : ComponentActivity` — full screen, keeps the screen on, any key finishes it.
  - String `photo_frame`.

- [ ] **Step 1: Write the failing test.**

```kotlin
class FrameCaptionTest {
    private val day = LocalDate.of(2023, 4, 12)
    @Test fun `the caption is the album and the long date`() {
        assertEquals("Кипр 04.2023 · 12 апреля 2023 г.", frameCaption("Кипр 04.2023", day, Locale.forLanguageTag("ru")))
        assertEquals("Cyprus · April 12, 2023", frameCaption("Cyprus", day, Locale.ENGLISH))
    }
    @Test fun `without an album the caption is the date`() {
        assertEquals("April 12, 2023", frameCaption(null, day, Locale.ENGLISH))
        assertEquals("April 12, 2023", frameCaption("  ", day, Locale.ENGLISH))
    }
}
```

- [ ] **Step 2: Run it, expect a compile failure**, then implement `frameCaption` (`DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)` in `locale`) and see it pass.
- [ ] **Step 3: `FrameView`.** Two full-screen `ImageView`s (centre crop) that swap roles, a bottom scrim, bottom-left the time (`HH:mm`, about 85 dp tall type, bold) over today's date (weekday, day and month in `AppLocale`), bottom-right the caption with the place under it (place line gone when null). `showPhoto` puts the bitmap on the hidden image, fades it in over 1 s while it scales 1.00→1.08 or 1.08→1.00 (alternating) over 16 s, then clears the other image's bitmap; it also shifts the two text blocks by a random offset within ±8 dp. `showClockOnly` hides photos, scrim and caption and centres the clock on the navy background; `tick` then moves it to a random spot.
- [ ] **Step 4: `FrameController`.** A loop on `scope`: take a batch; for each photo load its bitmap at 1920×1080 through `SingletonImageLoader.get(context)` (20 s limit), look up its place with `api.location` unless switched off, call `showPhoto`, wait 15 s; the next photo's bitmap is loaded during that wait. An empty batch, 5 failed loads in a row, or a `RateLimitedException` → `showClockOnly()` and 5 minutes without requests; a rate limit also switches place lookups off for this run. A once-a-minute `tick()`. `stop()` cancels everything and calls `view.release()`. No exception leaves the loop except cancellation.
- [ ] **Step 5: `FrameActivity` and the way in.** The activity shows a `FrameView` with a controller on its lifecycle scope; `dispatchKeyEvent` finishes it on any key down. Declare it in the manifest (not exported, landscape, the app's theme without a title). In the account dialog add an item "Photo frame" above "Add another account" that starts it; `AccountButton` gets `onFrame: () -> Unit`, passed from `TopBar`. String `photo_frame`: Photo frame / Фоторамка / Moldura digital / Marco de fotos / Cadre photo / Bilderrahmen.
- [ ] **Step 6: Emulator check.** Account → "Photo frame" opens it; a photo with a caption and the clock; 16 s later another photo; after the album's photos a different album's title. With `svc wifi disable` and `svc data disable`: within about 2 minutes the clock-only state, no crash in `logcat`. Any key closes it and focus is back on the account button.
- [ ] **Step 7: Run the tests and the checks.**
- [ ] **Step 8: Commit** — `Photo frame: the frame and its manual start`.

### Task 4: The screensaver

**Files:**
- Create: `app/src/main/java/com/jjmluz/photostv/FrameDream.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `FrameView`, `FrameController`.
- Produces: `class FrameDream : DreamService`, declared with `android.permission.BIND_DREAM_SERVICE`, the `android.service.dreams.DreamService` action, exported, labelled `photo_frame`.

- [ ] **Step 1: Implement.** `onAttachedToWindow`: not interactive, full screen, content view a `FrameView`. `onDreamingStarted`: a fresh scope on the main dispatcher and `controller.start()`. `onDreamingStopped` and `onDetachedFromWindow`: `controller.stop()` and cancel the scope (safe to call twice). The app's `http` and `api` are first touched on the main thread (they ask WebView for its user agent there).
- [ ] **Step 2: Run the checks.**
- [ ] **Step 3: TV check** (free TV; assign, check, restore, as in the Global Constraints): `Somnambulator` starts it; a photo from one of the customer's albums with the clock and a caption; the photo changes after about 16 s; BACK ends it. In `logcat`: no `FATAL`, no `rate limited`.
- [ ] **Step 4: Start and stop it five times in a row** on the TV; `dumpsys meminfo com.jjmluz.photostv` after the fifth is within 30 MB of after the first, and there is no crash.
- [ ] **Step 5: Commit** — `Photo frame: the screensaver`.

### Task 5: README and acceptance

**Files:**
- Modify: `README.md`

- [ ] **Step 1: README.** In "About this fork" add the photo frame; a section "Photo frame" with what it shows, the manual start, the two `adb` commands to assign it and to go back to the TV's own screensaver, and the note that when the screen goes dark is the TV's setting.
- [ ] **Step 2: Acceptance on the TV** with ours assigned for the check: leave the TV idle from its home screen until the screensaver starts by itself (10 minutes) and let it run until the TV sleeps or 9 minutes pass. Then from the log: requests no more often than one per frame, no failures, no `rate limited`; albums changed at least once.
- [ ] **Step 3: Restore the TV's screensaver**, run the full checks, commit — `README: the photo frame`.
- [ ] **Step 4: Ask the customer** whether to leave the photo frame assigned as the TV's screensaver; assign it only on a yes.
