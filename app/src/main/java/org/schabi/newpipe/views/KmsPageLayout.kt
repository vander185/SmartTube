package org.schabi.newpipe.views

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.FrameLayout

/**
 * KMS : racine de la page d'une vidéo.
 *
 * Quand la page est réduite à la petite fenêtre flottante, elle reste là, en tout petit et découpée
 * autour de l'image : elle ne doit alors plus recevoir les touchers, ils sont pour la liste derrière.
 */
class KmsPageLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    var touchable = true

    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        touchable && super.dispatchTouchEvent(event)
}
