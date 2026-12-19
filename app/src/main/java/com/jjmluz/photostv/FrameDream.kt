package com.jjmluz.photostv

import android.service.dreams.DreamService
import android.util.Log
import com.jjmluz.photostv.frame.FrameController
import com.jjmluz.photostv.frame.FrameView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The photo frame as the TV's screensaver: once it is the one the system uses, the idle TV shows
 * photos from the albums with a clock, whatever app was in front. Any key ends it, which is the
 * system's doing: a screensaver that isn't interactive is dismissed by the first key.
 *
 * To make it the TV's screensaver:
 * `adb shell settings put secure screensaver_components com.jjmluz.photostv/com.jjmluz.photostv.FrameDream`.
 */
class FrameDream : DreamService() {

    private var scope: CoroutineScope? = null
    private var controller: FrameController? = null
    private var view: FrameView? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        view = FrameView(this).also(::setContentView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        val view = view ?: return
        try {
            // On the main thread, before anything else needs them: the app's HTTP client asks
            // WebView for its user agent, which has to happen here.
            app.http
            app.api
        } catch (e: Exception) {
            // A screensaver that throws puts an error over whatever the TV was showing. The
            // controller still starts: its photos will fail the same way, inside its own guard,
            // and it keeps the clock going, which a bare view here would not.
            Log.w("PhotosTV", "Frame: the screensaver could not get at the library", e)
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
        controller = FrameController(this, view, scope).also { it.start() }
    }

    override fun onDreamingStopped() {
        end()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        end()
        view = null
        super.onDetachedFromWindow()
    }

    /** Stops the photos and everything waiting on them; fine to call twice. */
    private fun end() {
        controller?.stop()
        controller = null
        scope?.cancel()
        scope = null
    }
}
