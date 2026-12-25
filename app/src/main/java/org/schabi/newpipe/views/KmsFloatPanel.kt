package org.schabi.newpipe.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper

/**
 * KMS : ce qui se trouve par-dessus la petite fenêtre flottante de l'appli : les boutons lecture et
 * fermer, la ligne de progression, et les gestes (déplacer, agrandir à deux doigts, toucher).
 *
 * Cette vue couvre tout l'écran mais elle est transparente, et elle ne prend que les touchers qui
 * commencent sur la petite fenêtre : la déplacer ne demande ainsi aucune nouvelle mise en page.
 * L'image elle-même n'est pas ici, voir `KmsFloatingVideo`.
 */
class KmsFloatPanel @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    interface Listener {
        fun onOpen()
        fun onClose()
        fun onPlayPause()
        fun onDrag(dx: Float, dy: Float)
        fun onResize(factor: Float)
        fun onRelease(velocityX: Float, velocityY: Float)
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val card = RectF()
    private var radius = 0f
    private var progress = -1f

    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x33FFFFFF
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeWidth = LINE_DP * density
    }
    private val lineColor = ThemeHelper.resolveColorFromAttr(context, R.attr.kmsAccent)

    private val openArea = View(context)
    private val playButton = button(R.drawable.ic_pause, R.string.pause)
    private val closeButton = button(R.drawable.ic_close, R.string.close)

    private var velocity: VelocityTracker? = null
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan = 0f
    private var downX = 0f
    private var downY = 0f
    private var moving = false
    private var twoFingers = false

    init {
        openArea.contentDescription = context.getString(R.string.kms_float_open)
        openArea.setOnClickListener { listener?.onOpen() }
        playButton.setOnClickListener { listener?.onPlayPause() }
        closeButton.setOnClickListener { listener?.onClose() }
        addView(openArea, LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT))
        addView(playButton)
        addView(closeButton)
    }

    private fun button(@DrawableRes icon: Int, @StringRes label: Int) = ImageButton(context).apply {
        val size = (BUTTON_DP * density).roundToInt()
        val padding = (BUTTON_PADDING_DP * density).roundToInt()
        layoutParams = LayoutParams(size, size, Gravity.TOP or Gravity.LEFT)
        setPadding(padding, padding, padding, padding)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setBackgroundResource(R.drawable.kms_float_button)
        setImageResource(icon)
        setColorFilter(Color.WHITE)
        contentDescription = context.getString(label)
    }

    /** Place les boutons sur la petite fenêtre, qui vient de bouger ou de changer de taille. */
    fun place(newCard: RectF, newRadius: Float) {
        if (card == newCard && radius == newRadius) {
            return
        }
        card.set(newCard)
        radius = newRadius

        val width = card.width().roundToInt()
        val height = card.height().roundToInt()
        if (openArea.layoutParams.width != width || openArea.layoutParams.height != height) {
            openArea.layoutParams = LayoutParams(width, height, Gravity.TOP or Gravity.LEFT)
        }
        openArea.translationX = card.left
        openArea.translationY = card.top
        playButton.translationX = card.left
        playButton.translationY = card.top
        closeButton.translationX = card.right - closeButton.layoutParams.width
        closeButton.translationY = card.top

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // sinon, partir du bord de l'écran serait compris comme le geste « retour »
            val area = Rect()
            card.roundOut(area)
            systemGestureExclusionRects = listOf(area)
        }
        invalidate()
    }

    fun setPlaying(playing: Boolean) {
        playButton.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        playButton.contentDescription =
            context.getString(if (playing) R.string.pause else R.string.play)
    }

    /** @param newProgress de 0 à 1, ou une valeur négative pour un direct */
    fun setProgress(newProgress: Float) {
        if (progress != newProgress) {
            progress = newProgress
            invalidate()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val half = border.strokeWidth / 2
        canvas.drawRoundRect(
            card.left + half,
            card.top + half,
            card.right - half,
            card.bottom - half,
            radius,
            radius,
            border
        )
        if (progress >= 0) {
            val left = card.left + radius
            val right = card.right - radius
            val y = card.bottom - LINE_MARGIN_DP * density
            line.color = 0x66FFFFFF
            canvas.drawLine(left, y, right, y, line)
            line.color = lineColor
            canvas.drawLine(left, y, left + (right - left) * progress.coerceAtMost(1f), y, line)
        }
        super.dispatchDraw(canvas)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!card.contains(event.x, event.y)) {
                return false
            }
            parent.requestDisallowInterceptTouchEvent(true)
            moving = false
            twoFingers = false
            downX = event.x
            downY = event.y
            velocity?.recycle()
            velocity = VelocityTracker.obtain()
        }
        velocity?.addMovement(event)
        return super.dispatchTouchEvent(event)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> remember(event)

            MotionEvent.ACTION_POINTER_DOWN -> {
                moving = true
                twoFingers = true
                remember(event)
            }

            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    moving = true
                    remember(event)
                }
            }
        }
        return moving
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = middleX(event) - lastX
                val dy = middleY(event) - lastY
                val span = lastSpan
                remember(event)
                listener?.onDrag(dx, dy)
                if (min(span, lastSpan) > MIN_SPAN_DP * density) {
                    listener?.onResize(lastSpan / span)
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                twoFingers = true
                remember(event)
            }

            MotionEvent.ACTION_POINTER_UP -> remember(event)

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tracker = velocity
                velocity = null
                tracker?.computeCurrentVelocity(1000)
                if (twoFingers || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    listener?.onRelease(0f, 0f) // agrandie, pas lancée : elle reste dans son coin
                } else {
                    listener?.onRelease(tracker?.xVelocity ?: 0f, tracker?.yVelocity ?: 0f)
                }
                tracker?.recycle()
                moving = false
            }
        }
        return true
    }

    private fun remember(event: MotionEvent) {
        lastX = middleX(event)
        lastY = middleY(event)
        lastSpan = span(event)
    }

    /** écart entre deux doigts encore posés, 0 s'il n'y en a qu'un */
    private fun span(event: MotionEvent): Float {
        val leaving =
            if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) event.actionIndex else -1
        val staying = (0 until event.pointerCount).filter { it != leaving }
        if (staying.size < 2) {
            return 0f
        }
        val (a, b) = staying
        return hypot(event.getX(a) - event.getX(b), event.getY(a) - event.getY(b))
    }

    /** milieu des doigts posés, sans celui qui est en train de se lever */
    private fun middleX(event: MotionEvent) = middle(event) { event.getX(it) }

    private fun middleY(event: MotionEvent) = middle(event) { event.getY(it) }

    private inline fun middle(event: MotionEvent, coordinate: (Int) -> Float): Float {
        val leaving =
            if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) event.actionIndex else -1
        var sum = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i != leaving) {
                sum += coordinate(i)
                count++
            }
        }
        return if (count == 0) 0f else sum / count
    }

    companion object {
        private const val BUTTON_DP = 40f
        private const val BUTTON_PADDING_DP = 11f
        private const val LINE_DP = 2.5f
        private const val LINE_MARGIN_DP = 4f
        private const val MIN_SPAN_DP = 24f
    }
}
