package org.schabi.newpipe.fragments.detail

import android.animation.ValueAnimator
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.animation.doOnEnd
import androidx.core.content.edit
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.bottomsheet.BottomSheetBehavior
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.FragmentVideoDetailBinding
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.PlayerType
import org.schabi.newpipe.player.gesture.CustomBottomSheetBehavior
import org.schabi.newpipe.player.helper.KmsPip
import org.schabi.newpipe.player.helper.PlayerHolder
import org.schabi.newpipe.player.ui.MainPlayerUi
import org.schabi.newpipe.util.DeviceUtils
import org.schabi.newpipe.views.KmsFloatPanel
import org.schabi.newpipe.views.KmsPageLayout

/**
 * KMS : la vidéo continue dans une petite fenêtre flottante, comme YouTube Premium.
 *
 *  - **Dans l'appli** : quand on réduit la page d'une vidéo, elle rétrécit jusqu'à ne plus montrer que
 *    l'image, dans une petite fenêtre au-dessus des listes. On la déplace au doigt, on l'agrandit à
 *    deux doigts, on la touche pour revenir à la page.
 *  - **Hors de l'appli** : la fenêtre « picture-in-picture » d'Android, voir [KmsPip].
 *
 * Dans les deux cas l'image reste où elle est dans la page : la déplacer dans une autre vue détruirait
 * sa surface, d'où un écran noir de plusieurs secondes. C'est la page entière qui est réduite
 * et découpée autour de l'image. La position est recalculée juste avant chaque dessin de l'écran, donc
 * elle suit toute seule une vidéo d'une autre forme, le clavier, le plein écran…
 *
 * Sans lecteur vidéo (lecture audio, page pas encore lancée…), l'ancienne barre du bas reste utilisée.
 */
class KmsFloatingVideo(
    private val activity: AppCompatActivity,
    private val binding: FragmentVideoDetailBinding,
    private val sheet: BottomSheetBehavior<FrameLayout>,
    initialState: Int,
    private val host: Host
) {
    interface Host {
        fun kmsPlayer(): Player?

        /** la place prévue pour l'image dans la page est à recalculer : l'écran a changé de taille */
        fun kmsResizeVideo()

        /** la page réduite passe de la barre à la petite fenêtre, ou l'inverse */
        fun kmsFloatingChanged()
    }

    private val holder: FrameLayout = activity.findViewById(R.id.fragment_player_holder)
    private val parent = holder.parent as ViewGroup
    private val panel: KmsFloatPanel = activity.findViewById(R.id.kms_float_panel)
    private val page: KmsPageLayout = binding.root
    private val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
    private val density = activity.resources.displayMetrics.density

    /** la page réduite se montre (ou se montrera) comme une petite fenêtre, pas comme une barre */
    var isFloating = false
        private set

    // -- où en est la page : 1 = ouverte, 0 = réduite, -1 = fermée --
    private var state = initialState
    private var stableState = initialState
    var openness = when (initialState) {
        BottomSheetBehavior.STATE_EXPANDED -> 1f
        BottomSheetBehavior.STATE_HIDDEN -> -1f
        else -> 0f
    }
        private set
    private var scrollAtStart = 0

    // -- la petite fenêtre dans l'appli --
    private var onRight = prefs.getBoolean(KEY_RIGHT, true)
    private var onBottom = prefs.getBoolean(KEY_BOTTOM, true)
    private var size = prefs.getFloat(KEY_SIZE, 1f).coerceIn(MIN_SIZE, MAX_SIZE)
    private var dragX = 0f
    private var dragY = 0f
    private var shrink = 1f // passe de 1 à 0 quand on la ferme
    private var animator: ValueAnimator? = null
    private var topLimit = 0f
    private var bottomLimit = 0f
    private var limitsAt = 0L

    // -- la fenêtre d'Android --
    private var inPip = false
    private var leavingPip = false
    private var pipWidth = 0
    private var pipHeight = 0
    private var ownPageOpening = false
    private var sentPip: List<Any?>? = null
    private val lastOnScreen = Rect()

    // -- calculs --
    private var lastWidth = 0
    private var lastHeight = 0
    private val video = RectF()
    private val card = RectF()
    private val image = RectF()
    private val rect = Rect()
    private val point = IntArray(2)
    private val clip = Rect()
    private val appliedClip = Rect()
    private var appliedRadius = 0f
    private var styled = false

    private val outline = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(appliedClip, appliedRadius)
        }
    }

    private val drawListener = ViewTreeObserver.OnPreDrawListener { beforeDraw() }

    private val sendPip = Runnable { updatePip() }

    private val checkLimits = Runnable { holder.invalidate() }

    private val recheck = Runnable {
        if (state == BottomSheetBehavior.STATE_COLLAPSED && isFloating && !canFloat()) {
            setFloating(false)
        }
    }

    private val panelListener = object : KmsFloatPanel.Listener {
        override fun onOpen() {
            sheet.state = BottomSheetBehavior.STATE_EXPANDED
        }

        override fun onClose() = close()

        override fun onPlayPause() {
            // même effet que le bouton de la barre du bas
            binding.overlayPlayPauseButton.performClick()
        }

        override fun onDrag(dx: Float, dy: Float) {
            animator?.cancel()
            dragX += dx
            dragY += dy
            place()
        }

        override fun onResize(factor: Float) {
            size = (size * factor).coerceIn(MIN_SIZE, MAX_SIZE)
            place()
        }

        override fun onRelease(velocityX: Float, velocityY: Float) = settle(velocityX, velocityY)
    }

    init {
        panel.listener = panelListener
        holder.viewTreeObserver.addOnPreDrawListener(drawListener)
        // après une rotation, le lecteur n'est pas encore relié à la page, mais on sait déjà qu'il est là
        if (state == BottomSheetBehavior.STATE_COLLAPSED && isEnabled() &&
            PlayerHolder.getInstance().type == PlayerType.MAIN
        ) {
            setFloating(true)
            panel.postDelayed(recheck, RECHECK_MS)
        }
    }

    fun release() {
        animator?.cancel()
        panel.removeCallbacks(recheck)
        panel.removeCallbacks(sendPip)
        panel.removeCallbacks(checkLimits)
        panel.removeCallbacks(pipLeft)
        holder.viewTreeObserver.removeOnPreDrawListener(drawListener)
        if (panel.listener === panelListener) { // sinon une nouvelle page a déjà pris la place
            panel.listener = null
            reset()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ce que la page signale
    // ---------------------------------------------------------------------------------------------

    fun onStateChanged(newState: Int) {
        val from = stableState
        state = newState
        when (newState) {
            BottomSheetBehavior.STATE_DRAGGING, BottomSheetBehavior.STATE_SETTLING -> {
                if (from == BottomSheetBehavior.STATE_EXPANDED && !inPip) {
                    setFloating(canFloat())
                    scrollAtStart = appBarBehavior()?.topAndBottomOffset ?: 0
                }
            }

            BottomSheetBehavior.STATE_EXPANDED -> {
                stableState = newState
                openness = 1f
            }

            BottomSheetBehavior.STATE_COLLAPSED -> {
                stableState = newState
                openness = 0f
                scrollAtStart = 0
                refresh()
            }

            BottomSheetBehavior.STATE_HIDDEN -> {
                stableState = newState
                openness = -1f
                animator?.cancel()
                setFloating(false)
                shrink = 1f
                dragX = 0f
                dragY = 0f
            }
        }
        place()
        updatePip()
    }

    fun onSlide(offset: Float) {
        openness = offset
        if (isFloating) {
            // la page avait défilé : l'image revient en haut en même temps qu'elle rétrécit
            scrollPageTo((scrollAtStart * offset.coerceIn(0f, 1f)).roundToInt())
        }
        place()
    }

    /** Le lecteur a changé (lancé, arrêté, relié à la page, autre vidéo, pause…). */
    fun refresh() {
        if (state == BottomSheetBehavior.STATE_COLLAPSED) {
            if (canFloat()) {
                panel.removeCallbacks(recheck)
                setFloating(true)
            } else if (!isEnabled()) {
                setFloating(false) // l'option vient d'être coupée dans les réglages
            } else if (isFloating) {
                // une autre vidéo se prépare peut-être : on ne revient à la barre que si ça dure
                panel.removeCallbacks(recheck)
                panel.postDelayed(recheck, RECHECK_MS)
            }
        }
        place()
        updatePip()
    }

    fun setPlaying(playing: Boolean) = panel.setPlaying(playing)

    fun setProgress(position: Int, duration: Int) =
        panel.setProgress(if (duration > 0) position.toFloat() / duration else -1f)

    /**
     * La page réduite laisse toute la hauteur à la liste derrière elle. On le décide dès que la page
     * est ouverte : refaire la liste au moment où le doigt réduit la vidéo donnerait un à-coup.
     */
    fun leavesFullHeight(): Boolean = isFloating || (
        state != BottomSheetBehavior.STATE_COLLAPSED && isEnabled() &&
            host.kmsPlayer()?.videoPlayerSelected() != false
        )

    // ---------------------------------------------------------------------------------------------
    // La fenêtre d'Android, quand on quitte l'appli
    // ---------------------------------------------------------------------------------------------

    /** Ouvre la fenêtre tout de suite. @return faux si ce n'est pas le moment ou pas possible */
    fun enterPip(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !wantsPip()) {
            return false
        }
        return try {
            findVideo()
            sentPip = null
            activity.enterPictureInPictureMode(
                KmsPip.params(
                    video.width().roundToInt().coerceAtLeast(1),
                    video.height().roundToInt().coerceAtLeast(1),
                    if (isBar()) null else onScreen(),
                    true
                )
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Petite fenêtre refusée par le téléphone", e)
            false
        }
    }

    fun onPipChanged(pip: Boolean) {
        if (pip) {
            inPip = true
            leavingPip = false
            animator?.cancel()
            dragX = 0f
            dragY = 0f
            if (state == BottomSheetBehavior.STATE_COLLAPSED) {
                // en revenant dans l'appli, on retrouve la vidéo en grand, comme YouTube
                sheet.state = BottomSheetBehavior.STATE_EXPANDED
            }
        } else if (inPip) {
            inPip = false
            // on ne touche à rien tant que l'écran n'a pas repris sa taille, sinon on verrait
            // la page entière dans la petite fenêtre pendant un instant
            leavingPip = true
            pipWidth = parent.width
            pipHeight = parent.height
            panel.removeCallbacks(pipLeft)
            panel.postDelayed(pipLeft, PIP_LEAVE_MS)
        }
        place()
        holder.invalidate()
    }

    private val pipLeft = Runnable {
        if (leavingPip) {
            leavingPip = false
            host.kmsResizeVideo()
            place()
            updatePip()
        }
    }

    /**
     * Ouvrir une autre page de l'appli (réglages, téléchargements…) n'est pas « quitter l'appli ».
     * @param opening vrai juste avant de l'ouvrir, faux quand on est revenu
     */
    fun setOwnPageOpening(opening: Boolean) {
        ownPageOpening = opening
        updatePip()
    }

    private fun wantsPip(): Boolean {
        val player = host.kmsPlayer() ?: return false
        return !ownPageOpening &&
            KmsPip.isEnabled(activity) &&
            isVideoInPage(player) &&
            player.playWhenReady &&
            player.currentState != Player.STATE_COMPLETED &&
            stableState != BottomSheetBehavior.STATE_HIDDEN
    }

    /** Tient Android au courant : forme de l'image, endroit d'où part la fenêtre, et s'il l'ouvre. */
    fun updatePip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !KmsPip.isSupported(activity) ||
            state == BottomSheetBehavior.STATE_DRAGGING ||
            state == BottomSheetBehavior.STATE_SETTLING ||
            activity.isDestroyed || !findVideo()
        ) {
            return
        }
        val from = if (inPip || leavingPip || isBar()) null else onScreen()
        val width = video.width().roundToInt().coerceAtLeast(1)
        val height = video.height().roundToInt().coerceAtLeast(1)
        val auto = wantsPip()
        val pip = listOf(width * 100 / height, from, auto)
        if (pip == sentPip) {
            return
        }
        try {
            activity.setPictureInPictureParams(KmsPip.params(width, height, from, auto))
            sentPip = pip
        } catch (e: RuntimeException) {
            Log.w(TAG, "Petite fenêtre non réglée", e)
        }
    }

    /** la page réduite est l'ancienne barre du bas, sans image */
    private fun isBar(): Boolean = state == BottomSheetBehavior.STATE_COLLAPSED && !isFloating

    /** L'endroit de l'écran où se trouve l'image en ce moment. */
    private fun onScreen(): Rect {
        val area = if (state == BottomSheetBehavior.STATE_COLLAPSED) card else video
        val now = Rect()
        area.round(now)
        parent.getLocationInWindow(point)
        now.offset(point[0], point[1])
        return now
    }

    // ---------------------------------------------------------------------------------------------
    // Barre ou petite fenêtre ?
    // ---------------------------------------------------------------------------------------------

    private fun isEnabled(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && // avant, l'image ne se réduit pas
            !DeviceUtils.isTv(activity) &&
            prefs.getBoolean(activity.getString(R.string.kms_floating_video_key), true)

    private fun canFloat(): Boolean {
        val player = host.kmsPlayer() ?: return false
        return isEnabled() && isVideoInPage(player)
    }

    private fun isVideoInPage(player: Player): Boolean = player.videoPlayerSelected() &&
        mainUi(player)?.binding?.root?.parent === binding.playerPlaceholder

    private fun mainUi(player: Player?): MainPlayerUi? =
        player?.UIs()?.get(MainPlayerUi::class.java)?.orElse(null)

    private fun setFloating(floating: Boolean) {
        if (isFloating == floating) {
            return
        }
        isFloating = floating
        (sheet as? CustomBottomSheetBehavior)?.setKmsFloating(floating)
        if (floating && state == BottomSheetBehavior.STATE_COLLAPSED) {
            scrollPageTo(0) // la barre décale l'image vers le haut
        }
        if (!floating) {
            reset()
        }
        host.kmsFloatingChanged()
    }

    private fun appBarBehavior(): AppBarLayout.Behavior? =
        (binding.appBarLayout.layoutParams as? CoordinatorLayout.LayoutParams)
            ?.behavior as? AppBarLayout.Behavior

    private fun scrollPageTo(offset: Int) {
        val behavior = appBarBehavior() ?: return
        if (behavior.topAndBottomOffset != offset) {
            behavior.topAndBottomOffset = offset
            binding.appBarLayout.requestLayout()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Déplacer, agrandir, fermer
    // ---------------------------------------------------------------------------------------------

    private fun settle(velocityX: Float, velocityY: Float) {
        val sideways = abs(velocityX) > abs(velocityY)
        if (isThrownOut(-card.left / card.width(), -velocityX, !onRight, sideways) ||
            isThrownOut((card.right - parent.width) / card.width(), velocityX, onRight, sideways) ||
            isThrownOut((card.bottom - parent.height) / card.height(), velocityY, onBottom, !sideways)
        ) {
            close()
            return
        }
        // la fenêtre va dans le coin vers lequel on l'a lancée
        val endX = card.centerX() + velocityX * THROW_SECONDS
        val endY = card.centerY() + velocityY * THROW_SECONDS
        val left = card.left
        val top = card.top
        onRight = endX > parent.width / 2f
        onBottom = endY > (topLimit + bottomLimit) / 2
        dragX = 0f
        dragY = 0f
        findCard()
        dragX = left - card.left
        dragY = top - card.top
        prefs.edit {
            putBoolean(KEY_RIGHT, onRight)
            putBoolean(KEY_BOTTOM, onBottom)
            putFloat(KEY_SIZE, size)
        }
        val startX = dragX
        val startY = dragY
        animate(
            SETTLE_MS,
            step = { rest ->
                dragX = startX * rest
                dragY = startY * rest
            }
        )
    }

    /**
     * Poussée hors de l'écran : on la ferme. Seulement par le bord où elle est rangée : lancée d'un
     * côté à l'autre, elle va se ranger de l'autre côté, même si le geste est un peu trop long.
     * @param out    part de la fenêtre déjà sortie par ce bord de l'écran
     * @param speed  vitesse vers ce bord
     * @param docked la fenêtre était rangée contre ce bord avant le geste
     * @param along  le geste va surtout dans cette direction
     */
    private fun isThrownOut(out: Float, speed: Float, docked: Boolean, along: Boolean) = if (docked) {
        out > 0.33f || (out > 0.08f && along && speed > THROW_SPEED_DP * density)
    } else {
        out > 0.5f
    }

    private fun close() {
        host.kmsPlayer()?.pause()
        animate(
            CLOSE_MS,
            step = { rest -> shrink = rest },
            end = {
                if (shrink == 0f && state != BottomSheetBehavior.STATE_HIDDEN) {
                    sheet.state = BottomSheetBehavior.STATE_HIDDEN
                }
            }
        )
    }

    /** @param step reçoit ce qui reste à faire, de 1 à 0 */
    private fun animate(length: Long, step: (Float) -> Unit, end: () -> Unit = {}) {
        animator?.cancel()
        val animation = ValueAnimator.ofFloat(1f, 0f)
        animation.duration = length
        animation.interpolator = DecelerateInterpolator(1.6f)
        animation.addUpdateListener {
            step(it.animatedValue as Float)
            place()
        }
        animation.doOnEnd { end() }
        animator = animation
        animation.start()
    }

    // ---------------------------------------------------------------------------------------------
    // Calculs et dessin
    // ---------------------------------------------------------------------------------------------

    private fun beforeDraw(): Boolean {
        val width = parent.width
        val height = parent.height
        if (width == 0 || height == 0) {
            return true
        }
        val resized = lastWidth != 0 && (
            width != lastWidth ||
                (height != lastHeight && (inPip || leavingPip))
            )
        if (width != lastWidth || height != lastHeight) {
            limitsAt = 0 // le clavier s'ouvre, l'écran est partagé…
        }
        lastWidth = width
        lastHeight = height
        if (leavingPip && (width != pipWidth || height != pipHeight)) {
            leavingPip = false
        }
        if (resized) {
            host.kmsResizeVideo()
        }
        place()
        if (state == stableState && state != BottomSheetBehavior.STATE_HIDDEN &&
            !inPip && !leavingPip && dragX == 0f && dragY == 0f && findVideo()
        ) {
            val now = onScreen()
            if (now != lastOnScreen) {
                lastOnScreen.set(now)
                panel.removeCallbacks(sendPip)
                panel.postDelayed(sendPip, SEND_PIP_MS)
            }
        }
        return !resized // sinon, l'image suivante aura la nouvelle mise en page
    }

    private fun place() {
        val pip = inPip || leavingPip
        val reduced = isFloating && state != BottomSheetBehavior.STATE_HIDDEN && openness < 1f
        val settled = reduced && state == BottomSheetBehavior.STATE_COLLAPSED

        mainUi(host.kmsPlayer())?.kmsSetSmallWindow(pip || reduced)
        binding.overlayLayout.isInvisible = isFloating || pip
        page.touchable = pip || !settled
        page.importantForAccessibility = if (settled) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }

        if ((!pip && !reduced) || !findVideo()) {
            reset()
            return
        }

        if (pip) {
            panel.isVisible = false
            placeInPip()
            return
        }

        findCard()
        val target = RectF(card)
        if (shrink < 1f) {
            target.inset(card.width() * (1 - shrink) / 2, card.height() * (1 - shrink) / 2)
        }
        val open = openness.coerceIn(0f, 1f)
        val smallest = max(target.width() / video.width(), 0.01f)
        val scale = mix(smallest, 1f, open)
        val x = mix(target.left - video.left * smallest, 0f, open)
        var y = mix(target.top - video.top * smallest, 0f, open)
        if (openness < 0f) { // la page se ferme : la fenêtre sort par le bas
            y += -openness * (parent.height - card.top)
        }
        clip.set(
            mix(video.left, 0f, open).roundToInt(),
            mix(video.top, 0f, open).roundToInt(),
            mix(video.right, holder.width.toFloat(), open).roundToInt(),
            mix(video.bottom, holder.height.toFloat(), open).roundToInt()
        )
        val radius = RADIUS_DP * density
        transform(scale, x, y, mix(radius / smallest, 0f, open), if (settled) ELEVATION_DP else 0f)

        panel.isVisible = settled && shrink == 1f
        if (settled) {
            panel.place(card, radius)
        }
    }

    /** L'image remplit toute la fenêtre d'Android ; le reste de l'appli est caché derrière. */
    private fun placeInPip() {
        val width = parent.width.toFloat()
        val height = parent.height.toFloat()
        val scale = max(width / video.width(), height / video.height())
        video.roundOut(clip)
        transform(
            scale,
            width / 2 - video.centerX() * scale,
            height / 2 - video.centerY() * scale,
            0f,
            ELEVATION_DP
        )
    }

    /**
     * @param x      où se trouve le coin de la page réduite, par rapport à l'écran de l'appli
     * @param height ombre sous la fenêtre (en dp)
     */
    private fun transform(scale: Float, x: Float, y: Float, radius: Float, height: Float) {
        holder.pivotX = 0f
        holder.pivotY = 0f
        holder.scaleX = scale
        holder.scaleY = scale
        holder.translationX = x - holder.left
        holder.translationY = y - holder.top
        holder.translationZ = height * density
        if (!styled) {
            styled = true
            holder.outlineProvider = outline
            holder.clipToOutline = true
        }
        if (appliedRadius != radius || appliedClip != clip) {
            appliedRadius = radius
            appliedClip.set(clip)
            holder.invalidateOutline()
        }
    }

    private fun reset() {
        panel.isVisible = false
        if (!styled) {
            return
        }
        styled = false
        holder.clipToOutline = false
        holder.outlineProvider = ViewOutlineProvider.BACKGROUND
        holder.translationZ = 0f
        holder.scaleX = 1f
        holder.scaleY = 1f
        holder.translationX = 0f
        holder.translationY = 0f
        appliedClip.setEmpty()
    }

    /** Cherche l'image dans la page (sans compter la réduction de la page elle-même). */
    private fun findVideo(): Boolean {
        val player = host.kmsPlayer()
        val ui = mainUi(player)?.binding
        if (ui == null || ui.root.parent !== binding.playerPlaceholder) {
            return locate(binding.detailThumbnailRootLayout, video)
        }
        if (!locate(ui.root, video)) {
            return locate(binding.detailThumbnailRootLayout, video)
        }
        val surface = ui.surfaceView
        if (surface.isVisible && locate(surface, image)) {
            // mode « zoom » : l'image dépasse de sa place, et ce qui dépasse n'est pas montré
            image.inset(
                image.width() * (1 - surface.scaleX) / 2,
                image.height() * (1 - surface.scaleY) / 2
            )
            if (image.intersect(video)) {
                video.set(image)
            }
        }
        return true
    }

    private fun locate(view: View, result: RectF): Boolean {
        if (view.width == 0 || view.height == 0 || page.parent !== holder) {
            return false
        }
        rect.set(0, 0, view.width, view.height)
        holder.offsetDescendantRectToMyCoords(view, rect)
        result.set(rect)
        return true
    }

    /** Calcule la place de la petite fenêtre : dans un coin, entre le titre et les onglets du bas. */
    private fun findCard() {
        findLimits()
        val width = parent.width.toFloat()
        val margin = MARGIN_DP * density
        val shape = video.width() / video.height()
        // même surface pour toutes les formes : une vidéo verticale n'est ni énorme ni minuscule
        val base = min(min(width, parent.height.toFloat()) * WIDTH_PART, MAX_WIDTH_DP * density)
        var cardWidth = sqrt(base * base * 9f / 16f * shape) * size
        var cardHeight = cardWidth / shape
        val fit = min(
            1f,
            min(
                (width - 2 * margin) / cardWidth,
                (bottomLimit - topLimit - 2 * margin) / cardHeight
            )
        )
        cardWidth *= fit
        cardHeight *= fit
        val left = (if (onRight) width - margin - cardWidth else margin) + dragX
        val top = (if (onBottom) bottomLimit - margin - cardHeight else topLimit + margin) + dragY
        card.set(left, top, left + cardWidth, top + cardHeight)
    }

    private fun findLimits() {
        val now = SystemClock.uptimeMillis()
        if (limitsAt != 0L && now - limitsAt < LIMITS_MS) {
            // déjà vérifié il y a un instant : on revérifiera une fois quand tout sera calme
            panel.removeCallbacks(checkLimits)
            panel.postDelayed(checkLimits, LIMITS_MS)
            return
        }
        limitsAt = now
        val toolbar: View? = activity.findViewById(R.id.toolbar_layout)
        topLimit = if (toolbar != null && toolbar.isShown) toolbar.bottom.toFloat() else 0f

        // les onglets du bas n'existent que sur l'accueil : on garde leur hauteur pour que la fenêtre
        // ne saute pas quand on ouvre une chaîne ou la recherche
        val tabs: View? = activity.findViewById(R.id.main_tab_layout)
        if (tabs != null && tabs.isShown && tabs.isLaidOut) {
            tabs.getLocationInWindow(point)
            val tabsTop = point[1]
            parent.getLocationInWindow(point)
            val top = tabsTop - point[1]
            tabsHeight = if (top > parent.height / 2) tabs.height else 0
        }
        bottomLimit = (parent.height - tabsHeight).toFloat()
    }

    private fun mix(from: Float, to: Float, part: Float) = from + (to - from) * part

    companion object {
        private const val TAG = "KmsFloatingVideo"

        private const val KEY_RIGHT = "kms_floating_right"
        private const val KEY_BOTTOM = "kms_floating_bottom"
        private const val KEY_SIZE = "kms_floating_size"

        private const val WIDTH_PART = 0.56f
        private const val MAX_WIDTH_DP = 340f
        private const val MIN_SIZE = 0.8f
        private const val MAX_SIZE = 1.7f
        private const val MARGIN_DP = 10f
        private const val RADIUS_DP = 12f
        private const val ELEVATION_DP = 12f

        private const val SETTLE_MS = 260L
        private const val CLOSE_MS = 140L
        private const val THROW_SECONDS = 0.15f
        private const val THROW_SPEED_DP = 500f
        private const val RECHECK_MS = 900L
        private const val PIP_LEAVE_MS = 700L
        private const val LIMITS_MS = 250L
        private const val SEND_PIP_MS = 120L

        private var tabsHeight = 0
    }
}
