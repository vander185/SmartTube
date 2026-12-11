package org.schabi.newpipe.kms

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.util.image.CoilHelper

/**
 * KMS : finitions « style YouTube » des cartes vidéo (layout list_stream_card_item) :
 * avatar rond de la chaîne (image, sinon initiale), séparateur « • », durée aux coins arrondis, bouton ⋮.
 * Quand la vidéo n'a pas d'avatar (fil des abonnements, historique), on reprend celui de l'abonnement.
 */
object KmsCard {
    private val COLORS = intArrayOf(
        0xFF5C6BC0.toInt(), 0xFF26A69A.toInt(), 0xFFEF6C00.toInt(), 0xFF8D6E63.toInt(),
        0xFFAB47BC.toInt(), 0xFF42A5F5.toInt(), 0xFF66BB6A.toInt(), 0xFFEC407A.toInt()
    )

    @Volatile
    private var subscriptionAvatars: Map<String, String> = emptyMap()
    private var watcher: Disposable? = null

    private fun watchSubscriptions(view: View) {
        if (watcher != null) return
        synchronized(this) {
            if (watcher != null) return
            watcher = NewPipeDatabase.getInstance(view.context.applicationContext)
                .subscriptionDAO().getAll()
                .subscribeOn(Schedulers.io())
                .subscribe({ list: List<SubscriptionEntity> ->
                    subscriptionAvatars = list
                        .filter { !it.url.isNullOrEmpty() && !it.avatarUrl.isNullOrEmpty() }
                        .associate { key(it.url!!) to it.avatarUrl!! }
                }, { })
        }
    }

    private fun key(url: String) = url.trim().trimEnd('/').substringAfter("://").removePrefix("www.").removePrefix("m.")

    @JvmStatic
    @JvmOverloads
    fun bind(root: View, uploaderName: String?, uploaderUrl: String?, avatars: List<Image>? = null) {
        val letter = root.findViewById<TextView>(R.id.itemAvatarLetter) ?: return
        val avatar = root.findViewById<ImageView>(R.id.itemUploaderAvatar)
        watchSubscriptions(root)

        val name = uploaderName.orEmpty().trim()
        letter.text = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: ""
        (letter.background?.mutate() as? GradientDrawable)
            ?.setColor(COLORS[Math.floorMod(name.hashCode(), COLORS.size)])

        if (avatar != null) {
            val fromSub = uploaderUrl?.let { subscriptionAvatars[key(it)] }
            when {
                !avatars.isNullOrEmpty() -> {
                    avatar.visibility = View.VISIBLE
                    CoilHelper.loadAvatar(avatar, avatars)
                }
                !fromSub.isNullOrEmpty() -> {
                    avatar.visibility = View.VISIBLE
                    CoilHelper.loadAvatar(avatar, fromSub)
                }
                else -> {
                    avatar.setImageDrawable(null)
                    avatar.visibility = View.GONE
                }
            }
        }

        val uploader = root.findViewById<TextView>(R.id.itemUploaderView)
        val details = root.findViewById<TextView>(R.id.itemAdditionalDetails)
        root.findViewById<View>(R.id.itemDetailsSeparator)?.visibility =
            if (uploader != null && uploader.visibility == View.VISIBLE && !uploader.text.isNullOrBlank() &&
                details != null && details.visibility == View.VISIBLE && !details.text.isNullOrBlank()
            ) View.VISIBLE else View.GONE

        // la durée garde ses coins arrondis même quand le code d'origine change sa couleur (direct, etc.)
        root.findViewById<View>(R.id.itemDurationView)?.let { d ->
            val bg = d.background
            if (bg is ColorDrawable) {
                d.background = GradientDrawable().apply {
                    setColor(bg.color)
                    cornerRadius = 4 * d.resources.displayMetrics.density
                }
            }
        }

        // ⋮ = même menu qu'un appui long sur la vidéo
        root.findViewById<View>(R.id.itemMoreButton)?.setOnClickListener { root.performLongClick() }
    }
}
