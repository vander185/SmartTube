package org.schabi.newpipe.views

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import androidx.core.view.children
import kotlin.math.abs

/**
 * KMS : ranger un menu horizontal avec le doigt. On reste appuyé sur un bouton, il se soulève, on le
 * glisse et on le lâche où on veut. Relâché sans avoir bougé, il ouvre ses options (renommer…).
 *
 * Marche pour toute rangée placée dans un défilement horizontal : menu de l'accueil, catégories des
 * téléchargements et onglets principaux.
 */
class KmsDragSort(
    private val scroll: HorizontalScrollView,
    private val row: ViewGroup,
    private val listener: Listener
) {
    interface Listener {
        /** Ce bouton peut changer de place ; les autres gardent la leur. */
        fun canMove(index: Int): Boolean

        /** Le bouton [from] a été lâché à la place [to] : enregistrer l'ordre et refaire la rangée. */
        fun onMoved(from: Int, to: Int)

        /** Appui long sans bouger (ou touche longue d'une télécommande). */
        fun onHold(index: Int, view: View)
    }

    private val density = row.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(row.context).scaledTouchSlop

    private var dragged: View? = null
    private var from = 0
    private var to = 0
    private var moved = false
    private var fingerDown = false
    private var finger = 0f // où est le doigt, sur l'écran
    private var fingerStart = 0f
    private var scrollStart = 0
    private val place = IntArray(2)

    /** Un bouton est dans la main : ne pas refaire la rangée maintenant. */
    val isDragging get() = dragged != null

    /** À appeler chaque fois que la rangée vient d'être remplie. */
    @SuppressLint("ClickableViewAccessibility") // les touchers simples restent ceux du bouton
    fun attach() {
        forget()
        row.clipChildren = false // un bouton soulevé dépasse un peu de la rangée
        row.clipToPadding = false
        row.children.forEachIndexed { index, view ->
            if (listener.canMove(index)) {
                view.setOnTouchListener(::onTouch)
                view.setOnLongClickListener(::onLongClick)
            }
        }
    }

    private fun onTouch(view: View, event: MotionEvent): Boolean {
        finger = event.rawX
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> fingerDown = true

            MotionEvent.ACTION_MOVE -> if (dragged === view) {
                follow()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                fingerDown = false
                if (dragged === view) {
                    release(event.actionMasked == MotionEvent.ACTION_CANCEL)
                    return true
                }
            }
        }
        return false
    }

    private fun onLongClick(view: View): Boolean {
        val index = row.indexOfChild(view)
        if (index < 0 || isDragging) return false
        if (!fingerDown) { // télécommande, clavier ou lecteur d'écran : pas de doigt à suivre
            listener.onHold(index, view)
            return true
        }
        dragged = view
        from = index
        to = index
        moved = false
        fingerStart = finger
        scrollStart = scroll.scrollX
        // plus personne d'autre ne prend le doigt : ni le défilement, ni le passage d'un onglet à l'autre
        row.requestDisallowInterceptTouchEvent(true)
        view.isPressed = false
        view.animate().scaleX(LIFT).scaleY(LIFT).translationZ(LIFT_DP * density).setDuration(SHORT_MS).start()
        scroll.postOnAnimation(edgeScroller)
        return true // le téléphone vibre un peu
    }

    /** Le bouton suit le doigt et les autres s'écartent. */
    private fun follow() {
        val view = dragged ?: return
        val offset = finger - fingerStart + (scroll.scrollX - scrollStart)
        if (!moved && abs(offset) < slop) return
        moved = true
        view.translationX = offset

        // la place est celle du bouton le plus loin dont le milieu a été dépassé
        val rightward = if (row.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1
        var target = from
        row.children.forEachIndexed { index, child ->
            if (child === view || !listener.canMove(index)) return@forEachIndexed
            val middle = child.left + child.width / 2f
            val onRight = (index - from) * rightward > 0
            val passed = if (onRight) view.right + offset > middle else view.left + offset < middle
            if (passed && abs(index - from) > abs(target - from)) target = index
        }
        if (target != to) {
            to = target
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            row.children.forEachIndexed { index, child ->
                if (child !== view && listener.canMove(index)) {
                    child.animate().translationX(shift(index)).setDuration(SHORT_MS).start()
                }
            }
        }
    }

    /** De combien le bouton [index] se pousse pour laisser la place. */
    private fun shift(index: Int): Float {
        val towardsStart = when (index) {
            in (from + 1)..to -> 1
            in to until from -> -1
            else -> return 0f
        }
        return -towardsStart * size(from) * direction()
    }

    private fun direction() = if (row.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1

    /** Largeur d'un bouton, avec l'espace qui le sépare du suivant. */
    private fun size(index: Int): Float {
        val view = row.getChildAt(index) ?: return 0f
        val margins = view.layoutParams as? ViewGroup.MarginLayoutParams
        return view.width + (margins?.let { it.marginStart + it.marginEnd } ?: 0).toFloat()
    }

    private fun release(cancelled: Boolean) {
        val view = dragged ?: return
        scroll.removeCallbacks(edgeScroller)
        row.requestDisallowInterceptTouchEvent(false)
        val start = from
        val end = if (cancelled) from else to
        if (end == start) {
            row.children.forEach { it.animate().translationX(0f).setDuration(SHORT_MS).start() }
        }
        val distance = when {
            end > start -> ((start + 1)..end).sumOf { size(it).toDouble() }.toFloat()
            end < start -> -(end until start).sumOf { size(it).toDouble() }.toFloat()
            else -> 0f
        }
        val hold = !moved && !cancelled
        view.animate().translationX(distance * direction()).scaleX(1f).scaleY(1f).translationZ(0f)
            .setDuration(SHORT_MS)
            .withEndAction {
                if (dragged !== view) return@withEndAction // la rangée a été refaite entre-temps
                forget()
                if (end != start) listener.onMoved(start, end)
            }
            .start()
        if (hold) listener.onHold(start, view)
    }

    /** Remet tout à plat. */
    private fun forget() {
        dragged = null
        fingerDown = false
        scroll.removeCallbacks(edgeScroller)
        row.children.forEach {
            it.animate().cancel()
            it.translationX = 0f
            it.translationZ = 0f
            it.scaleX = 1f
            it.scaleY = 1f
        }
    }

    /** Près d'un bord, la rangée défile pour aller plus loin que l'écran. */
    private val edgeScroller = object : Runnable {
        override fun run() {
            if (dragged == null || !fingerDown) return
            scroll.getLocationOnScreen(place)
            val edge = EDGE_DP * density
            val left = finger - place[0]
            val right = place[0] + scroll.width - finger
            val speed = when {
                !moved -> 0f
                left < edge -> (left.coerceAtLeast(0f) / edge) - 1
                right < edge -> 1 - (right.coerceAtLeast(0f) / edge)
                else -> 0f
            }
            if (speed != 0f) {
                val before = scroll.scrollX
                scroll.scrollBy((speed * SCROLL_DP * density).toInt(), 0)
                if (scroll.scrollX != before) follow()
            }
            scroll.postOnAnimation(this)
        }
    }

    companion object {
        private const val LIFT = 1.1f
        private const val LIFT_DP = 8f
        private const val SHORT_MS = 160L
        private const val EDGE_DP = 56f
        private const val SCROLL_DP = 9f
    }
}
