package com.jjmluz.photostv

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.MediaItem
import com.jjmluz.photostv.data.Page
import com.jjmluz.photostv.data.Person
import com.jjmluz.photostv.data.PhotosApi
import kotlinx.coroutines.delay
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.random.Random

/*
 * Debug builds on an emulator show a made-up library instead of Google Photos, so the UI can be
 * tried without signing in. Images come from picsum.photos.
 */

private const val DEMO_HOST = "demo.invalid"
private const val PAGE = 60

private val onEmulator = Build.HARDWARE == "ranchu" || Build.FINGERPRINT.contains("generic")

fun demoApi(): PhotosApi? = if (onEmulator) DemoPhotosApi() else null

/**
 * On an emulator shaped like a phone, hides the phone's status and navigation bars: a TV has none,
 * and they would sit over the top bar and the photos.
 */
fun demoBars(app: Application) {
    if (!onEmulator) return
    app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).run {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    })
}

/** Public sample clips of different lengths, standing in for the library's videos. */
private val sampleVideos = listOf(
    "https://media.w3.org/2010/05/sintel/trailer.mp4",
    "https://archive.org/download/ElephantsDream/ed_1024_512kb.mp4",
    "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/1080/Big_Buck_Bunny_1080_10s_1MB.mp4",
)

/**
 * Turns demo URLs ("https://demo.invalid/<seed>=w400-h400-…") into picsum.photos images, and video
 * renditions ("…=m37") into sample clips. The HLS stream is refused so the fallback path runs too.
 */
fun demoImages(): Interceptor? = if (!onEmulator) null else Interceptor { chain ->
    val url = chain.request().url
    if (url.host != DEMO_HOST) return@Interceptor chain.proceed(chain.request())
    val (seed, params) = url.encodedPath.removePrefix("/").split("=", limit = 2) + listOf("")
    if (params == "mm,hls") {
        return@Interceptor Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(404)
            .message("Not Found")
            .body("".toResponseBody())
            .build()
    }
    if (params in setOf("m37", "m22", "dv")) {
        val clip = sampleVideos[seed.filter(Char::isDigit).toInt() % sampleVideos.size]
        return@Interceptor chain.proceed(chain.request().newBuilder().url(clip.toHttpUrl()).build())
    }
    val w = Regex("w(\\d+)").find(params)?.groupValues?.get(1) ?: "400"
    val h = Regex("-h(\\d+)").find(params)?.groupValues?.get(1) ?: "400"
    // Square crops stay square; everything else keeps a 3:2 landscape frame within the box.
    val (width, height) = if ("-c" in params) w to h else minOf(w.toInt(), h.toInt() * 3 / 2).let { it.toString() to (it * 2 / 3).toString() }
    chain.proceed(chain.request().newBuilder().url("https://picsum.photos/seed/$seed/$width/$height".toHttpUrl()).build())
}

private class DemoPhotosApi : PhotosApi(OkHttpClient()) {
    private val day = 24 * 60 * 60 * 1000L
    private val offset = 60 * 60 * 1000L

    private val items: List<MediaItem> = run {
        val random = Random(7)
        var time = System.currentTimeMillis() - 2 * 60 * 60 * 1000L
        List(400) { i ->
            // Bursts of photos a few minutes to hours apart, with gaps of days between outings.
            time -= random.nextLong(10, 180) * 60 * 1000L + if (random.nextInt(10) == 0) random.nextLong(1, 15) * day else 0
            MediaItem(
                key = "demo$i",
                // The newest photo is the first one on screen; this seed picks a pleasant one.
                baseUrl = "https://$DEMO_HOST/" + if (i == 0) "lake" else "photo$i",
                width = 3000,
                height = 2000,
                timestamp = time,
                timezoneOffsetMs = offset,
                durationMs = if (i % 11 == 4) random.nextLong(5_000, 180_000) else null,
            )
        }
    }

    private val albumList = listOf(
        "Thailand holiday", "Christmas 2025", "Wedding", "Weekend in Paris", "Birthday",
        "Hikes", "Beach", "Garden", "Trip to London", "Family",
    ).mapIndexed { i, title ->
        Album("album$i", title, "https://$DEMO_HOST/album$i", 20 + i * 13, authKey = null)
    }

    private val peopleList = listOf("Sarah", "Michael", "Lily", "John", "Emma", "Grandma", "Oliver", "Rachel", "Thomas", "Max")
        .mapIndexed { i, name -> Person("person$i", name, "https://$DEMO_HOST/face$i", 300 - i * 25) }

    // By item number, mod 6; the third is the photo shown in the README's viewer screenshot.
    private val places = listOf("Bangkok, Thailand", "Paris, France", "Bryce Canyon, Utah", null, "London, United Kingdom", null)

    override suspend fun connect(): String = "demo@example.com"

    override fun reset() {}

    override suspend fun timeline(pageId: String?): Page<MediaItem> = slice(items, pageId)

    override suspend fun timelineAt(timestamp: Long, pageSize: Int): Page<MediaItem> {
        val start = items.indexOfFirst { it.timestamp <= timestamp }
        if (start < 0) return Page(emptyList(), null)
        return slice(items, start.toString(), pageSize)
    }

    override suspend fun albums(pageId: String?): Page<Album> = Page(albumList, null)

    override suspend fun albumItems(album: Album, pageId: String?): Page<MediaItem> =
        slice(items.filterIndexed { i, _ -> i % albumList.size == albumList.indexOf(album) || i % 7 == 0 }, pageId)

    override suspend fun people(pageId: String?): Page<Person> = Page(peopleList, null)

    override suspend fun personItems(person: Person, pageId: String?): Page<MediaItem> =
        slice(items.filterIndexed { i, _ -> i % 3 == peopleList.indexOfFirst { it.key == person.key } % 3 }, pageId)

    private var failed = false

    /** Searching for "fail" fails the first time, to see the error page and its Retry. */
    override suspend fun search(query: String, pageId: String?): Page<MediaItem> {
        if (query == "fail" && !failed) {
            failed = true
            throw java.io.IOException("Demo: the first search for \"fail\" fails")
        }
        return slice(items.filterIndexed { i, _ -> (i + query.length) % 3 == 0 }, pageId)
    }

    override suspend fun favorites(pageId: String?): Page<MediaItem> =
        slice(items.filterIndexed { i, _ -> i % 5 == 0 }, pageId)

    override suspend fun location(key: String): String? {
        delay(150)
        return places[key.removePrefix("demo").toInt() % places.size]
    }

    private suspend fun <T> slice(all: List<T>, pageId: String?, size: Int = PAGE): Page<T> {
        delay(300)
        val start = pageId?.toInt() ?: 0
        val end = (start + size).coerceAtMost(all.size)
        return Page(all.subList(start, end), end.takeIf { it < all.size }?.toString())
    }
}
