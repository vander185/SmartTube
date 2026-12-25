package org.schabi.newpipe.download

import android.content.Context
import android.os.Bundle
import android.text.InputFilter
import android.view.LayoutInflater
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.DialogEditTextBinding
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.views.addKmsChip

/**
 * KMS : dans la fenêtre de téléchargement, la catégorie où ranger la vidéo. Celle qui correspond au
 * sujet donné par YouTube est déjà choisie ; on peut en toucher une autre, aucune, ou en créer une.
 */
class KmsCategoryPicker(
    private val scroll: HorizontalScrollView,
    private val row: LinearLayout,
    info: StreamInfo,
    saved: Bundle?
) {
    private val context: Context = row.context
    private val names = ArrayList(KmsDownloads.categories(context))

    /** null = sans catégorie */
    var chosen: String? = null
        private set

    init {
        if (saved != null && saved.containsKey(STATE)) {
            chosen = saved.getString(STATE)
        } else {
            chosen = KmsDownloads.suggested(context, info)
        }
        show()
    }

    fun save(state: Bundle) = state.putString(STATE, chosen)

    private fun show() {
        // une catégorie proposée mais pas encore créée : elle ne le sera qu'au téléchargement
        chosen?.let { name -> if (names.none { it == name }) names.add(name) }
        row.removeAllViews()
        row.addKmsChip(context.getString(R.string.kms_dl_no_category), chosen == null) { choose(null) }
        names.forEach { name ->
            val chip = row.addKmsChip(name, chosen == name) { choose(name) }
            if (chosen == name) {
                scroll.post { scroll.smoothScrollTo(chip.left - (scroll.width - chip.width) / 2, 0) }
            }
        }
        row.addKmsChip("+ " + context.getString(R.string.kms_dl_new_category), false) { askNew() }
    }

    private fun choose(name: String?) {
        chosen = name
        show()
    }

    private fun askNew() {
        val input = DialogEditTextBinding.inflate(LayoutInflater.from(context))
        input.dialogEditText.setHint(R.string.kms_dl_category_hint)
        input.dialogEditText.filters = arrayOf(InputFilter.LengthFilter(30))
        AlertDialog.Builder(context)
            .setTitle(R.string.kms_dl_new_category)
            .setView(input.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.dialogEditText.text.toString().trim()
                if (name.isNotEmpty()) choose(KmsDownloads.addCategory(context, name))
            }
            .show()
    }

    private companion object {
        const val STATE = "kms_category"
    }
}
