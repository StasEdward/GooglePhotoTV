package com.jjmluz.photostv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.jjmluz.photostv.frame.FrameController
import com.jjmluz.photostv.frame.FrameView

/**
 * The photo frame opened by hand from the app, to see it without waiting for the TV to go idle.
 * It is the same frame the screensaver shows; any key closes it.
 */
class FrameActivity : ComponentActivity() {

    private var controller: FrameController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Unlike the screensaver, this is the app in front: the TV would otherwise put its own screensaver over it.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val view = FrameView(this)
        setContentView(view)
        controller = FrameController(this, view, lifecycleScope).also { it.start() }
    }

    /** Out of sight, the frame has no one to show photos to: it ends rather than go on loading them. */
    override fun onStop() {
        super.onStop()
        if (!isFinishing) finish()
    }

    override fun onDestroy() {
        controller?.stop()
        controller = null
        super.onDestroy()
    }

    /** Any key closes the frame, as it would a screensaver. The key that opened it is still on its way up: only presses count. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0) finish()
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = true
}
