# TV Redesign, Part 1 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the TV app a new look, a top bar with five sections, a cinematic Home screen and a Favorites section, as the approved mockup (variant A) shows.

**Architecture:** The shell stays "top bar over a page per section"; `MainViewModel` keeps all state. New pure logic (Back rules, showcase selection, "on this day") lives in small files with unit tests; Compose screens stay thin and are checked on the TV. One new read-only request (`favorites`) is added to `PhotosApi` and verified on the customer's account before anything depends on it.

**Tech Stack:** Kotlin, Jetpack Compose for TV (`androidx.tv:tv-material`), Coil 3, OkHttp, JUnit 4. Build with `./gradlew.bat` on JDK 17.

**Spec:** `docs/superpowers/specs/2026-12-19-tv-redesign-design.md` (Russian). The look is the mockup `.superpowers/brainstorm/1452-1797687520/content/nav-variants.html`, variant A.

## Global Constraints

- The app only reads the library: add no request that writes (no favorite toggle).
- Canvas is **960×540 dp** (TV reports 1920×1080 px at density 320). Mockup pixels ÷ 2 = dp. Where a number here disagrees with the mockup, the mockup wins.
- Colors: background `#0D1028`, card/placeholder surface `#171A3A`, accent `#6F5BD6` (light `#B9A8FF`), focus `#9EF0D0`, text white, secondary text white 70 %. Mint is used only for the remote's focus and the current month in the month panel.
- Focus = 3 dp mint border + scale (grid tiles ×1.05, Home row cards ×1.08). Corners about 10 dp. No blur or other heavy effects; only alpha and scale animations.
- Every new string goes into all six languages: `values`, `values-pt`, `values-es`, `values-fr`, `values-de`, `values-ru`. Follow each file's existing plural quantities and its typographic apostrophe (`’`).
- Requests to Google that page or repeat run one at a time with at least 700 ms between them.
- Focus restore after the viewer, a month jump and leaving an album must keep working.
- Commits: local, on `main`, one per task; do not push, do not create tags. End each message with `Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>`.
- Checks for every task: `./gradlew.bat --no-daemon --console=plain testDebugUnitTest lintDebug :app:assembleRelease` ends with `BUILD SUCCESSFUL`.
- **TV checks** (device `10.100.102.120:5555`, shared with other people):
  1. `adb -s 10.100.102.120:5555 shell dumpsys activity activities | grep topResumedActivity` — if another app that is not `com.jjmluz.photostv` or the launcher is in front, do not launch; report and wait.
  2. `adb -s 10.100.102.120:5555 install -r app/build/outputs/apk/release/app-release.apk`
  3. `adb -s 10.100.102.120:5555 shell monkey -p com.jjmluz.photostv -c android.intent.category.LEANBACK_LAUNCHER 1`
  4. Drive with `adb … shell input keyevent DPAD_UP|DPAD_DOWN|DPAD_LEFT|DPAD_RIGHT|DPAD_CENTER|BACK`, capture with `adb … exec-out screencap -p > <scratchpad>/<name>.png`, read `adb … logcat -d -s PhotosTV:V AndroidRuntime:E`.

## Review Focus

1. **No albums in the library** — Home still opens: the showcase shows the newest photo with one "Slideshow" button. (Task 5, `showcaseAlbums` test + TV-independent fallback branch.)
2. **Album that starts with videos, or has only videos** — "Slideshow" starts on the first photo; with no photo at all the viewer opens without a slideshow and nothing crashes. (Task 5, `firstPhotoIndex` tests.)
3. **"On this day" edge dates** — 29 February, an empty month index, and a reply whose photos are from neighbouring days must give no wrong cards. (Task 6, `memoryDates` and `itemsOn` tests.)
4. **A Home row's request fails or is rate limited** — that row is absent; the rest of Home works and shows no error screen. (Task 6, step 6.)
5. **Blank or very long album title** — blank shows the "Untitled" string; long titles are cut to two lines on the showcase and one line on cards. (Task 5, step 6.)

---

### Task 1: Favorites request and section (gate)

**Files:**
- Modify: `app/src/main/java/com/jjmluz/photostv/data/PhotosApi.kt`, `MainViewModel.kt`, `ui/HomeScreen.kt`, `ui/MediaGridView.kt`, `app/src/debug/java/com/jjmluz/photostv/Demo.kt`, the six `strings.xml`
- Create: `app/src/main/java/com/jjmluz/photostv/ui/FavoritesScreen.kt`

**Interfaces:**
- Produces: `open suspend fun PhotosApi.favorites(pageId: String?): Page<MediaItem>`; `Tab.Favorites`; `MainViewModel.favorites: MediaGrid`; `@Composable fun FavoritesTab(vm: MainViewModel)`; `MediaGridView(..., emptyTitle: Int = R.string.photos_empty, emptyMessage: Int = R.string.photos_empty_message)`.

- [ ] **Step 1: Add `favorites` to `PhotosApi`.** Same shape as `personItems`: `rpc("EzkLib", ["Favorites", [[5, "8", 0, 9]], pageId])`, items at `[0]` through `parseMediaItem`, next page at `[1]`. Log one line: `Favorites: <n> on this page, flagged=<k>, more=<bool>`, where `k` counts raw items whose last element has key `"163238866"` with a truthy first value.
- [ ] **Step 2: Demo override.** In the debug `DemoPhotosApi`, `favorites` returns every fifth demo item through `slice`.
- [ ] **Step 3: Wire the section.** `enum class Tab { Photos, Albums, Favorites, People }`. `favorites = MediaGrid(Feed(viewModelScope, MediaItem::key, api::favorites))`, refreshed wherever `albums` is, reset in `resetLibrary`, with its own branch in `toFirstItem` (same as Photos without the date-jump case). `FavoritesTab` is `MediaGridView(grid = vm.favorites, groupByDay = false, …)` with the favorites empty texts. Tab entry icon `Icons.Outlined.FavoriteBorder`.
- [ ] **Step 4: Strings ×6.** `tab_favorites`, `favorites_empty`, `favorites_empty_message`:

| | tab | empty | message |
| --- | --- | --- | --- |
| en | Favorites | No favorites | Photos you mark as favorites in Google Photos show up here. |
| ru | Избранное | Нет избранного | Здесь появятся фото, отмеченные звёздочкой в Google Фото. |
| pt | Favoritos | Sem favoritos | As fotos que marcar como favoritas no Google Fotos aparecem aqui. |
| es | Favoritos | No hay favoritos | Las fotos que marques como favoritas en Google Fotos aparecen aquí. |
| fr | Favoris | Aucun favori | Les photos ajoutées aux favoris dans Google Photos s’affichent ici. |
| de | Favoriten | Keine Favoriten | Fotos, die Sie in Google Fotos als Favoriten markieren, erscheinen hier. |

- [ ] **Step 5: Build and run the checks** (Global Constraints). Expected: `BUILD SUCCESSFUL`, 30 tests pass.
- [ ] **Step 6: Verify on the TV — this is the gate.** Install, open the Favorites tab, capture the screen and the `Favorites:` log line. It passes when the request answers without an error and the photos are the customer's favorites, not the whole library (`flagged` equals the page count, or the customer confirms from the screenshot). **If it fails, stop and report:** the spec's fallback is to ship without Favorites (four sections, no Favorites row), and Tasks 4–6 drop every Favorites item.
- [ ] **Step 7: Commit** — `Add a Favorites section`.

### Task 2: Palette and focus style

**Files:**
- Modify: `ui/theme/Theme.kt`, `ui/Common.kt`, `ui/TimelinePanel.kt`

**Interfaces:**
- Produces: `val FocusMint = Color(0xFF9EF0D0)` and `val Accent = Color(0xFF6F5BD6)` in `ui/theme/Theme.kt`; `TileShape = RoundedCornerShape(10.dp)`; `ImageTile(..., focusedScale: Float = 1.05f)`.

- [ ] **Step 1: Replace the color scheme** with the Global Constraints palette: `background`/`surface` `#0D1028`, `surfaceVariant` `#171A3A`, `onSurface`/`onBackground` white, `onSurfaceVariant` white 70 %, `primary` `#B9A8FF`, `primaryContainer` `#6F5BD6` with white on it, `secondaryContainer` `#2A2E5C` with white on it, `inverseSurface` white with `inverseOnSurface` `#10122B`, `borderVariant` `#2A2E5C`. Keep the error colors.
- [ ] **Step 2: Focus style.** `ImageTile`'s focused border becomes 3 dp `FocusMint`, its scale the new `focusedScale` parameter. The current month marker in `TimelinePanel` (the `isCurrent` color) becomes `FocusMint`.
- [ ] **Step 3: Build and run the checks.**
- [ ] **Step 4: TV check.** Capture Photos, an open album, People, the month panel open, the slideshow menu and the account dialog. Text must be readable on every one and the focused element unmistakable.
- [ ] **Step 5: Commit** — `New palette and mint focus`.

### Task 3: Larger grids, month title, album cards

**Files:**
- Modify: `ui/Common.kt`, `ui/MediaGridView.kt`, `ui/HomeScreen.kt` (`PhotosTab`), `ui/AlbumsScreen.kt`, `data/Models.kt`
- Test: `app/src/test/java/com/jjmluz/photostv/data/ModelsTest.kt`, new `app/src/test/java/com/jjmluz/photostv/ui/MonthTitleTest.kt`

**Interfaces:**
- Produces: `const val TILE_ASPECT = 1.5f`; `fun monthTitle(month: YearMonth, locale: Locale): String`; `fun Album.coverUrl(w: Int, h: Int): String?`; `@Composable fun LabelCard(url: String?, title: String, subtitle: String?, onClick: () -> Unit, modifier: Modifier = Modifier, focusedScale: Float = 1.05f)` in `ui/Common.kt` (image with a bottom scrim, subtitle above title, both one line).

- [ ] **Step 1: Write the failing tests.**

```kotlin
// MonthTitleTest
@Test fun `month title is the capitalised standalone month and the year`() {
    assertEquals("Июнь 2026", monthTitle(YearMonth.of(2026, 6), Locale.forLanguageTag("ru")))
    assertEquals("June 2026", monthTitle(YearMonth.of(2026, 6), Locale.ENGLISH))
}
// ModelsTest
@Test fun `album cover takes a width and a height`() {
    assertEquals("https://lh3/a=w600-h400-c-k-no-rw", Album("k", "t", "https://lh3/a", 3, null).coverUrl(600, 400))
    assertNull(Album("k", "t", null, 3, null).coverUrl(600, 400))
}
```

- [ ] **Step 2: Run them, expect failures** — `./gradlew.bat --no-daemon :app:testDebugUnitTest --tests "*MonthTitleTest" --tests "*ModelsTest"` fails to compile on the missing functions.
- [ ] **Step 3: Implement.** `monthTitle` uses the pattern `LLLL yyyy` in `locale`, first letter capitalised. `coverUrl(w, h)` mirrors the existing `coverUrl(px)`.
- [ ] **Step 4: Media grid.** `COLUMNS = 4`; tiles use `aspectRatio(TILE_ASPECT)`. Applies to Photos, Favorites, album and person pages. Day headers and grouping stay as they are (album: none; person: by day).
- [ ] **Step 5: Month title on Photos.** Above the grid, pinned (it does not scroll), `monthTitle` of the first visible photo's month in `AppLocale`, `headlineLarge`; nothing while the grid is empty.
- [ ] **Step 6: Album list.** 4 columns of `LabelCard` at `TILE_ASPECT`: cover `coverUrl(600, 400)`, title (or `album_untitled`), subtitle the item count. The placeholder icon stays for albums without a cover. People stays 6 columns.
- [ ] **Step 7: Run the tests and the checks**, expect all green.
- [ ] **Step 8: TV check.** Photos shows 4 tiles a row and the month title follows scrolling and a month jump; focus still returns to the same tile after the viewer and after leaving an album.
- [ ] **Step 9: Commit** — `Larger tiles, month title, album cards`.

### Task 4: Top bar

**Files:**
- Create: `ui/TopBar.kt`, `ui/MainScreen.kt` (replaces `ui/HomeScreen.kt`), `ui/PhotosScreen.kt` (receives `PhotosTab`)
- Delete: `ui/HomeScreen.kt`
- Modify: `MainActivity.kt`

**Interfaces:**
- Produces: `@Composable fun MainScreen(vm: MainViewModel)`; `@Composable fun TopBar(vm: MainViewModel, transparent: Boolean, modifier: Modifier = Modifier)`; `PageStartPadding` moves to `ui/MainScreen.kt` unchanged.

- [ ] **Step 1: Move and rename** `HomeScreen` → `MainScreen` and `PhotosTab` → `ui/PhotosScreen.kt`, behaviour unchanged; build.
- [ ] **Step 2: Build `TopBar`** to the mockup: app mark at the start; the sections as text in the centre, one per `Tab.entries`, selected = bold with a 2.5 dp white underline, focused = mint frame; at the end a clock (`HH:mm`, re-read every minute) and the existing `AccountButton`. Keep today's behaviour exactly: a section is selected when focus reaches it, a click re-selects it, focus coming up from the page lands on the selected section, and Up on the bar calls `vm.refresh()`. `transparent = false` draws the background color behind the bar.
- [ ] **Step 3: Build and run the checks.**
- [ ] **Step 4: TV check.** All four sections switch by moving focus; Up refreshes; the account dialog opens; the clock shows the TV's time.
- [ ] **Step 5: Commit** — `New top bar`.

### Task 5: Home — showcase and navigation

**Files:**
- Create: `app/src/main/java/com/jjmluz/photostv/Navigation.kt`, `ui/HomeTab.kt`
- Modify: `MainViewModel.kt`, `MainActivity.kt`, `ui/MainScreen.kt`, `ui/PhotosScreen.kt`, `ui/ViewerScreen.kt`, `data/Models.kt`, `data/PhotosApi.kt`, the six `strings.xml`
- Test: new `app/src/test/java/com/jjmluz/photostv/NavigationTest.kt`, `data/ModelsTest.kt`

**Interfaces:**
- Consumes: `LabelCard`, `monthTitle`, `Album.coverUrl(w, h)`, `TopBar(transparent)`.
- Produces:
  - `enum class Tab { Home, Photos, Albums, Favorites, People }`, default and reset value `Tab.Home`.
  - `Album(..., val startMs: Long? = null, val endMs: Long? = null)` and `val Album.month: YearMonth?` (from `startMs`, UTC).
  - `class Viewer(val grid: MediaGrid, val startIndex: Int, val slideshow: Boolean = false)`.
  - In `Navigation.kt`: `enum class BackAction { CloseAlbum, ClosePerson, FocusFirstItem, GoHome, FocusShowcase, Exit }`; `fun backAction(tab: Tab, albumOpen: Boolean, personOpen: Boolean, openedFromHome: Boolean, onFirstItem: Boolean, homeFocusInRows: Boolean): BackAction`; `fun showcaseAlbums(albums: List<Album>): List<Album>`; `fun firstPhotoIndex(items: List<MediaItem>, from: Int): Int?`.
  - In `MainViewModel`: `var homeRestoreKey: String?` (observable; Home focuses that element and clears it), `var homeFocusedKey: String?`, `fun openAlbumFromHome(album: Album, returnKey: String)`, `fun openPersonFromHome(person: Person, returnKey: String)`, `fun openViewerFromHome(grid: MediaGrid, index: Int, returnKey: String, slideshow: Boolean = false)`, `fun playAlbum(album: Album, returnKey: String)`. Home element keys: `"hero-play"`, `"hero-open"`, and `"<row>:<item key>"` for row cards.
  - `@Composable fun HomeTab(vm: MainViewModel)`.

- [ ] **Step 1: Write the failing tests.**

```kotlin
// NavigationTest
private fun back(tab: Tab, album: Boolean = false, person: Boolean = false, fromHome: Boolean = false, first: Boolean = false, rows: Boolean = false) =
    backAction(tab, album, person, fromHome, first, rows)

@Test fun `home exits from the showcase and returns to it from the rows`() {
    assertEquals(BackAction.Exit, back(Tab.Home))
    assertEquals(BackAction.FocusShowcase, back(Tab.Home, rows = true))
}
@Test fun `a section goes to its first item, then home`() {
    for (tab in listOf(Tab.Photos, Tab.Albums, Tab.Favorites, Tab.People)) {
        assertEquals(BackAction.FocusFirstItem, back(tab))
        assertEquals(BackAction.GoHome, back(tab, first = true))
    }
}
@Test fun `an open album or person closes, or returns home when opened from there`() {
    assertEquals(BackAction.CloseAlbum, back(Tab.Albums, album = true))
    assertEquals(BackAction.GoHome, back(Tab.Albums, album = true, fromHome = true))
    assertEquals(BackAction.ClosePerson, back(Tab.People, person = true))
    assertEquals(BackAction.GoHome, back(Tab.People, person = true, fromHome = true))
}
@Test fun `an album open in another section does not affect back`() {
    assertEquals(BackAction.FocusFirstItem, back(Tab.Photos, album = true))
}
@Test fun `the showcase takes the first eight albums that have a cover`() {
    val albums = (1..12).map { Album("a$it", "t", if (it % 3 == 0) null else "u$it", 1, null) }
    assertEquals(listOf("a1", "a2", "a4", "a5", "a7", "a8", "a10", "a11"), showcaseAlbums(albums).map { it.key })
}
@Test fun `a slideshow starts on the first photo at or after the start`() {
    fun item(k: String, video: Boolean) = MediaItem(k, "u", 1, 1, 0, 0, if (video) 1000L else null)
    val items = listOf(item("v1", true), item("p1", false), item("v2", true))
    assertEquals(1, firstPhotoIndex(items, 0))
    assertNull(firstPhotoIndex(items, 2))
    assertNull(firstPhotoIndex(emptyList(), 0))
}
// ModelsTest
@Test fun `an album's month comes from its first date`() {
    assertEquals(YearMonth.of(2026, 6), Album("k", "t", null, 1, null, startMs = 1_780_272_000_000).month)
    assertNull(Album("k", "t", null, 1, null).month)
}
```

- [ ] **Step 2: Run them, expect compile failures** — `./gradlew.bat --no-daemon :app:testDebugUnitTest --tests "*NavigationTest" --tests "*ModelsTest"`.
- [ ] **Step 3: Implement `Navigation.kt` and the `Album` fields.** `parseAlbum` reads the range from `meta[2][5]` and `meta[2][6]`. Run the tests, expect them to pass.
- [ ] **Step 4: View model.** Add `Tab.Home`; `back()` executes `backAction` and still returns `false` only for `Exit`. `GoHome` sets `tab = Home` and `homeRestoreKey` to the stored return key when the album, person or viewer was opened from Home, else `"hero-play"`. `closeViewer` does the same for a viewer opened from Home instead of setting the grid's restore key. `playAlbum` makes the album's grid, loads its first page and opens the viewer on it with `slideshow = true`. `resetLibrary` clears all of this. Remove `initialFocusDone` and the start-up focus on the newest photo in `PhotosTab`: with Home first it would pull focus out of the top bar when passing over Photos.
- [ ] **Step 5: Viewer.** When `viewer.slideshow` is set, once items have loaded move to `firstPhotoIndex(items, viewer.startIndex)` and start the slideshow, one time only; with no photo, stay a normal viewer.
- [ ] **Step 6: `HomeTab` showcase.** Full-screen backdrop `coverUrl(1920, 1080)` under a left and bottom gradient to the background color; title (two lines at most, `album_untitled` when blank), a line `monthTitle(album.month) · <item count>` (only the count when there is no month), and two buttons, "Slideshow" (`"hero-play"`, existing `slideshow` string → `vm.playAlbum`) and "Open" (`"hero-open"` → `vm.openAlbumFromHome`). While either button has focus, the next of `showcaseAlbums(...)` takes over every 12 s with a 0.7 s cross-fade of backdrop and text together. With no album to show: the newest library photo as backdrop, no title, and only "Slideshow", which opens the library viewer with `slideshow = true`. `MainScreen` draws Home under a transparent `TopBar`. On launch and on `homeRestoreKey`, focus goes to the named element.
- [ ] **Step 7: Strings ×6.** `tab_home`: Home / Главная / Início / Inicio / Accueil / Start. `open`: Open / Открыть / Abrir / Abrir / Ouvrir / Öffnen.
- [ ] **Step 8: Run the tests and the checks.**
- [ ] **Step 9: TV check.** Launch lands on Home with "Слайд-шоу" focused; the album changes after 12 s; "Слайд-шоу" plays that album and Back returns to the same button; "Открыть" shows the album and Back returns to "Открыть"; from the first photo of Photos, Back goes Home; Back on the showcase leaves the app. Compare the showcase date with the album's real dates — if it is off by decades the range is in seconds, not milliseconds: fix `Album.month` and its test.
- [ ] **Step 10: Commit** — `Home screen with an album showcase`.

### Task 6: Home rows and "On this day"

**Files:**
- Create: `data/OnThisDay.kt`
- Modify: `MainViewModel.kt`, `ui/HomeTab.kt`, the six `strings.xml`
- Test: new `app/src/test/java/com/jjmluz/photostv/data/OnThisDayTest.kt`

**Interfaces:**
- Consumes: `LabelCard`, the Home keys and `open…FromHome` functions from Task 5, `MainViewModel.months` (`MonthIndex`).
- Produces: `data class DayMemory(val yearsAgo: Int, val date: LocalDate, val items: List<MediaItem>)`; `fun memoryDates(today: LocalDate, months: List<YearMonth>, maxYears: Int = 10): List<LocalDate>`; `fun itemsOn(date: LocalDate, items: List<MediaItem>): List<MediaItem>`; `class OnThisDay(api: PhotosApi, scope: CoroutineScope) { val memories: StateFlow<List<DayMemory>>; fun load(today: LocalDate, months: List<YearMonth>); fun clear() }`; `MainViewModel.onThisDay`.

- [ ] **Step 1: Write the failing tests.**

```kotlin
private val today = LocalDate.of(2026, 12, 19)
private fun item(key: String, date: String) =
    MediaItem(key, "u", 1, 1, LocalDateTime.parse("${date}T12:00:00").toInstant(ZoneOffset.UTC).toEpochMilli(), 0, null)

@Test fun `only years whose month has photos are asked for`() {
    val months = listOf(YearMonth.of(2025, 12), YearMonth.of(2023, 12), YearMonth.of(2023, 11))
    assertEquals(listOf(LocalDate.of(2025, 12, 19), LocalDate.of(2023, 12, 19)), memoryDates(today, months))
}
@Test fun `nothing is asked for before the month index has loaded`() {
    assertEquals(emptyList<LocalDate>(), memoryDates(today, emptyList()))
}
@Test fun `no more than ten years back`() {
    val months = (2010..2025).map { YearMonth.of(it, 12) }
    assertEquals((2016..2025).reversed().map { LocalDate.of(it, 12, 19) }, memoryDates(today, months))
}
@Test fun `the 29th of February only matches leap years`() {
    val months = (2020..2027).map { YearMonth.of(it, 2) }
    assertEquals(listOf(LocalDate.of(2024, 2, 29), LocalDate.of(2020, 2, 29)), memoryDates(LocalDate.of(2028, 2, 29), months))
}
@Test fun `only photos taken on that date count`() {
    val items = listOf(item("a", "2025-12-20"), item("b", "2025-12-19"), item("c", "2025-12-18"))
    assertEquals(listOf("b"), itemsOn(LocalDate.of(2025, 12, 19), items).map { it.key })
}
```

- [ ] **Step 2: Run them, expect compile failures** — `./gradlew.bat --no-daemon :app:testDebugUnitTest --tests "*OnThisDayTest"`.
- [ ] **Step 3: Implement the two functions**, run the tests, expect them to pass. `itemsOn` compares each item's own `localDateTime` date.
- [ ] **Step 4: Implement `OnThisDay`.** `load` does nothing when it has already loaded for `today`. Otherwise, for each of `memoryDates`, newest first: `api.timelineAt(<end of that date in the TV's time zone>, pageSize = 30)`, keep `itemsOn`, publish a `DayMemory` when any remain; wait 700 ms between requests; a failed request skips that year. The view model owns one instance, clears it in `resetLibrary`, and Home calls `load(LocalDate.now(), months)` once the month index and the other rows have loaded.
- [ ] **Step 5: Rows under the showcase**, in this order, each with a title and at most 15 cards, cards about 190×140 dp (people: round portraits with the name under them), `focusedScale = 1.08f`. Moving down from the showcase scrolls the rows into view.

| Row (title string) | Source | Card | On click |
| --- | --- | --- | --- |
| `row_on_this_day` | `onThisDay.memories` | first photo of the day, subtitle `years_ago` | `openViewerFromHome` on a one-page grid of that day's photos, index 0 |
| `tab_albums` | `vm.albums` | cover, title | `openAlbumFromHome` |
| `tab_people` | `vm.people` | face, name | `openPersonFromHome` |
| `tab_favorites` | `vm.favorites.feed` | photo | `openViewerFromHome(vm.favorites, index, …)` |
| `row_recent` | `vm.photos.feed` | photo, video badge | `openViewerFromHome(vm.photos, index, …)` |

- [ ] **Step 6: Empty and failed rows.** A row with no items, still loading, or whose feed has an error is not shown; Home never shows `FeedError` for a row.
- [ ] **Step 7: Strings ×6.** `row_on_this_day`: On this day / В этот день / Neste dia / En este día / Ce jour-là / An diesem Tag. `row_recent`: Recent / Недавние / Recentes / Recientes / Récents / Zuletzt. Plural `years_ago`: en "%d year ago" / "%d years ago"; ru one "%d год назад", few "%d года назад", many "%d лет назад", other "%d года назад"; pt "há %d ano" / "há %d anos"; es "hace %d año" / "hace %d años"; fr "il y a %d an" / "il y a %d ans"; de "vor %d Jahr" / "vor %d Jahren".
- [ ] **Step 8: Run the tests and the checks.**
- [ ] **Step 9: TV check.** Every row with data shows; each card opens what the table says and Back returns focus to that card; Back from a row goes to the showcase. In the log, the "on this day" requests are spaced by at least 700 ms and no `rate limited` line appears.
- [ ] **Step 10: Commit** — `Home rows and On this day`.

### Task 7: README and acceptance

**Files:**
- Modify: `README.md`

- [ ] **Step 1: README.** In "About this fork" add the new look, Home and Favorites; update the feature list's **Tabs** and **Back** entries to the new behaviour. Say that the screenshots still show the original design.
- [ ] **Step 2: Full check** — the Global Constraints command; then walk the spec's "Как понять, что готово" list on the TV.
- [ ] **Step 3: Capture one screenshot per screen** (Home showcase, Home rows, Photos, Albums, an album, Favorites, People, a person) for the customer.
- [ ] **Step 4: Commit** — `README: new look, Home and Favorites`.
