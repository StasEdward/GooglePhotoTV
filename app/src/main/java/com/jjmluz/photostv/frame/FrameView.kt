package com.jjmluz.photostv.frame

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jjmluz.photostv.ui.capitalized
import com.jjmluz.photostv.ui.localizedFormatter
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/** How long a photo's slow zoom runs: a little longer than it stays, so it never stops moving. */
private const val ZOOM_MS = 16_000L
private const val ZOOM = 1.08f

private const val BACKGROUND = 0xFF0D1028.toInt()

private val ClockFormat = DateTimeFormatter.ofPattern("HH:mm")

/**
 * The photo frame: a photo across the screen that slowly zooms, the time and today's date at the
 * bottom left, and a caption for the photo at the bottom right. Plain views, so that a screensaver
 * (which is not an activity) and an activity can both show it.
 *
 * Nothing stays where it is for longer than a photo, to spare the screen: the text blocks shift a
 * little with every photo, and with no photo to show ([showClockOnly]) the clock moves on each
 * [tick].
 */
@SuppressLint("ViewConstructor", "SetTextI18n")
class FrameView(context: Context) : FrameLayout(context) {

    // The second lies over the first; they take turns showing.
    private val images = Array(2) {
        ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0f
        }
    }
    private var showing = -1
    private var zoomIn = true
    private val animators = ArrayList<Animator>()

    private val scrim = View(context).apply {
        // Dark at the bottom, clear from the middle up.
        background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xB8000000.toInt(), Color.TRANSPARENT, Color.TRANSPARENT))
        visibility = GONE
    }
    private val time = text(85f, bold = true)
    private val date = text(20f).apply { alpha = 0.92f }
    private val caption = text(18f).apply {
        gravity = Gravity.END
        oneLine()
    }
    private val place = text(15f).apply {
        gravity = Gravity.END
        oneLine()
        alpha = 0.85f
        visibility = GONE
    }
    private val clockBlock = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(time)
        addView(date)
    }
    private val captionBlock = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.END
        addView(caption)
        addView(place)
        visibility = GONE
    }
    private var clockOnly = true

    init {
        setBackgroundColor(BACKGROUND)
        images.forEach { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(clockBlock, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = dp(40f).toInt()
            bottomMargin = dp(40f).toInt()
        })
        addView(captionBlock, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = dp(40f).toInt()
            bottomMargin = dp(46f).toInt()
        })
        tick()
    }

    /** Brings [bitmap] in over the photo showing, with [caption] and, if known, the [place] it was taken in. */
    fun showPhoto(bitmap: Bitmap, caption: String, place: String?) {
        val incoming = if (showing == 0) 1 else 0
        val outgoing = showing
        showing = incoming
        clockOnly = false

        val image = images[incoming]
        image.setImageBitmap(bitmap)
        val (from, to) = if (zoomIn) 1f to ZOOM else ZOOM to 1f
        zoomIn = !zoomIn
        image.scaleX = from
        image.scaleY = from
        run(ObjectAnimator.ofPropertyValuesHolder(image, PropertyValuesHolder.ofFloat(SCALE_X, from, to), PropertyValuesHolder.ofFloat(SCALE_Y, from, to)).apply {
            duration = ZOOM_MS
            interpolator = LinearInterpolator()
        })
        // The upper image fades in over the lower one; the lower one is uncovered by the upper fading out.
        val fade = if (incoming == 1 || outgoing < 0) {
            image.alpha = 0f
            ObjectAnimator.ofFloat(image, ALPHA, 0f, 1f)
        } else {
            image.alpha = 1f
            ObjectAnimator.ofFloat(images[outgoing], ALPHA, 1f, 0f)
        }
        run(fade.apply {
            duration = FADE_MS
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    // The photo that left gives up its bitmap: two are held at most.
                    if (outgoing >= 0 && showing == incoming) {
                        images[outgoing].alpha = 0f
                        images[outgoing].setImageDrawable(null)
                    }
                }
            })
        })

        this.caption.text = caption
        setPlace(place)
        scrim.visibility = VISIBLE
        captionBlock.visibility = VISIBLE
        // A few dp off, a different way each time.
        clockBlock.translationX = dp(Random.nextInt(-8, 9).toFloat())
        clockBlock.translationY = dp(Random.nextInt(-8, 9).toFloat())
        captionBlock.translationX = dp(Random.nextInt(-8, 9).toFloat())
        captionBlock.translationY = dp(Random.nextInt(-8, 9).toFloat())
    }

    /** Sets where the photo showing was taken, when that arrives after the photo; null hides the line. */
    fun setPlace(place: String?) {
        this.place.text = place.orEmpty()
        this.place.visibility = if (place.isNullOrBlank()) GONE else VISIBLE
    }

    /** With nothing to show: just the time and the date on the app's dark background. */
    fun showClockOnly() {
        stopAnimations()
        images.forEach {
            it.alpha = 0f
            it.setImageDrawable(null)
        }
        showing = -1
        scrim.visibility = GONE
        captionBlock.visibility = GONE
        clockOnly = true
        moveClock()
    }

    /** Brings the time and date up to date; with no photo showing, also moves them somewhere else. */
    fun tick() {
        time.text = LocalTime.now().format(ClockFormat)
        date.text = LocalDate.now().format(localizedFormatter("EEEEdMMMM")).capitalized()
        if (clockOnly) moveClock()
    }

    /** Stops everything that moves and lets go of the photos. */
    fun release() {
        stopAnimations()
        images.forEach { it.setImageDrawable(null) }
        showing = -1
    }

    /** Puts the clock at a random spot of the screen, once the view knows its size. */
    private fun moveClock() {
        post {
            val roomX = width - clockBlock.width - 2 * dp(40f)
            val roomY = height - clockBlock.height - 2 * dp(40f)
            if (roomX <= 0 || roomY <= 0) return@post
            // Translations are measured from the block's own corner, the bottom left.
            clockBlock.translationX = Random.nextFloat() * roomX
            clockBlock.translationY = -Random.nextFloat() * roomY
        }
    }

    private fun run(animator: Animator) {
        animators += animator
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                animators -= animation
            }
        })
        animator.start()
    }

    private fun stopAnimations() {
        // A copy: cancelling removes each from the list.
        animators.toList().forEach { it.cancel() }
        animators.clear()
    }

    private fun text(sizeDp: Float, bold: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp)
        setTextColor(Color.WHITE)
        includeFontPadding = false
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setShadowLayer(dp(4f), 0f, dp(1f), 0x99000000.toInt())
    }

    /** Keeps a long album name or place to one line, clear of the clock on the other side. */
    private fun TextView.oneLine() {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        maxWidth = dp(500f).toInt()
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
}
