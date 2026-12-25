package org.schabi.newpipe.fragments.list.search

import android.content.ClipDescription
import android.content.ClipboardManager
import android.view.View
import android.view.ViewTreeObserver
import android.widget.EditText
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import java.util.function.Consumer
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.util.urlfinder.UrlFinder

/**
 * KMS : bouton « Coller » dans la barre de recherche, quand elle est vide et qu'un texte a été copié.
 * L'appui long dans la barre marche toujours, mais il faut le connaître.
 */
class KmsPaste(
    private val field: EditText,
    private val button: View,
    private val onLink: Consumer<String>,
    private val onText: Runnable
) : ClipboardManager.OnPrimaryClipChangedListener, ViewTreeObserver.OnWindowFocusChangeListener {

    private val clipboard = ContextCompat.getSystemService(field.context, ClipboardManager::class.java)
    private val watcher = field.doAfterTextChanged { update() }

    init {
        button.setOnClickListener { paste() }
        clipboard?.addPrimaryClipChangedListener(this)
        field.viewTreeObserver.addOnWindowFocusChangeListener(this)
        update()
    }

    fun stop() {
        button.setOnClickListener(null)
        button.isVisible = false
        field.removeTextChangedListener(watcher)
        clipboard?.removePrimaryClipChangedListener(this)
        field.viewTreeObserver.removeOnWindowFocusChangeListener(this)
    }

    override fun onPrimaryClipChanged() = update()

    /** Android ne laisse voir le presse-papiers qu'à l'appli qui est devant : lien copié ailleurs. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) update()
    }

    private fun update() {
        button.isVisible = field.text.isNullOrEmpty() && hasText()
    }

    // on ne regarde que le genre de contenu : lire le texte ferait dire à Android « collé depuis… »
    private fun hasText(): Boolean = try {
        val kind = clipboard?.takeIf { it.hasPrimaryClip() }?.primaryClipDescription
        kind != null && (
            kind.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
                kind.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
            )
    } catch (_: RuntimeException) {
        false // presse-papiers refusé par le téléphone
    }

    private fun paste() {
        val text = try {
            clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                ?.coerceToText(field.context)?.toString()?.trim().orEmpty()
        } catch (_: RuntimeException) {
            ""
        }
        if (text.isEmpty()) {
            button.isVisible = false
            return
        }
        // « Regarde cette vidéo : https://… » : on ne garde que le lien
        val link = UrlFinder.firstUrlFromInput(text)?.takeIf(::canOpen)
        field.setText(link ?: text)
        field.setSelection(field.text.length)
        if (link != null) onLink.accept(link) else onText.run()
    }

    private fun canOpen(link: String): Boolean = try {
        NewPipe.getServiceByUrl(link)
        true
    } catch (_: ExtractionException) {
        false
    }
}
