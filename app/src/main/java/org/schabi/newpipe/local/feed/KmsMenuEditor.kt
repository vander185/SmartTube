package org.schabi.newpipe.local.feed

import android.content.Context
import android.content.Intent
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.getSystemService
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.DialogEditTextBinding
import org.schabi.newpipe.settings.SettingsActivity
import org.schabi.newpipe.views.KmsDragSort

/**
 * KMS : modifier le menu horizontal sans quitter l'accueil. Appui long sur un bouton : on le glisse où
 * on veut, ou on le relâche pour le renommer, l'enlever ou en ajouter un.
 *
 * @param onChanged le menu vient d'être enregistré : refaire la rangée
 */
class KmsMenuEditor(private val context: Context, private val onChanged: () -> Unit) : KmsDragSort.Listener {

    private fun shown() = KmsMenu.load(context).filter { it.visible }

    private fun save(entries: List<KmsMenu.Entry>) {
        KmsMenu.save(context, entries)
        onChanged()
    }

    override fun canMove(index: Int) = true

    override fun onMoved(from: Int, to: Int) = save(KmsMenu.move(KmsMenu.load(context), from, to))

    override fun onHold(index: Int, view: View) {
        val entry = shown().getOrNull(index) ?: return
        val last = shown().size - 1
        PopupMenu(context, view).apply {
            if (needsMoveButtons(view)) {
                if (index > 0) menu.add(0, LEFT, 0, R.string.kms_move_before)
                if (index < last) menu.add(0, RIGHT, 1, R.string.kms_move_after)
            }
            menu.add(0, RENAME, 2, R.string.rename)
            if (entry.id != KmsMenu.ALL) menu.add(0, REMOVE, 3, R.string.kms_menu_remove)
            menu.add(0, ADD, 4, R.string.kms_menu_add)
            menu.add(0, CUSTOMIZE, 5, R.string.kms_customize)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    LEFT -> onMoved(index, index - 1)
                    RIGHT -> onMoved(index, index + 1)
                    RENAME -> askRename(entry)
                    REMOVE -> remove(entry)
                    ADD -> askNew(index)
                    CUSTOMIZE -> openCustomize(context)
                }
                true
            }
        }.show()
    }

    private fun remove(entry: KmsMenu.Entry) {
        save(KmsMenu.load(context).onEach { if (it.id == entry.id) it.visible = false })
        Toast.makeText(context, R.string.kms_menu_removed, Toast.LENGTH_LONG).show()
    }

    private fun askRename(entry: KmsMenu.Entry) {
        val old = KmsMenu.label(context, entry)
        askText(R.string.rename, old) { text ->
            if (text != old && isFree(text, entry.id)) save(KmsMenu.rename(KmsMenu.load(context), entry.id, text))
        }
    }

    private fun askNew(index: Int) = askText(R.string.kms_menu_add, null) { text ->
        if (!isFree(text, null)) return@askText
        val all = KmsMenu.load(context)
        // juste après le bouton sur lequel on a appuyé
        val after = shown().getOrNull(index)?.id
        all.add(all.indexOfFirst { it.id == after } + 1, KmsMenu.Entry(KmsMenu.customId(text)))
        save(all)
    }

    private fun isFree(text: String, except: String?): Boolean {
        val taken = KmsMenu.load(context)
            .any { it.id != except && KmsMenu.label(context, it).equals(text, ignoreCase = true) }
        if (taken) Toast.makeText(context, R.string.kms_menu_add_exists, Toast.LENGTH_SHORT).show()
        return !taken
    }

    private fun askText(title: Int, old: String?, done: (String) -> Unit) {
        val input = DialogEditTextBinding.inflate(LayoutInflater.from(context))
        input.dialogEditText.setHint(R.string.kms_menu_add_hint)
        input.dialogEditText.filters = arrayOf(InputFilter.LengthFilter(30))
        old?.let {
            input.dialogEditText.setSelectAllOnFocus(true) // taper remplace l'ancien nom
            input.dialogEditText.setText(it)
        }
        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(input.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                input.dialogEditText.text.toString().trim().ifEmpty { null }?.let(done)
            }
            .show()
    }

    companion object {
        private const val LEFT = 1
        private const val RIGHT = 2
        private const val RENAME = 3
        private const val REMOVE = 4
        private const val ADD = 5
        private const val CUSTOMIZE = 6

        /** Sans doigt à glisser (télécommande, lecteur d'écran), le déplacement est dans les options. */
        @JvmStatic
        fun needsMoveButtons(view: View): Boolean = !view.isInTouchMode ||
            view.context.getSystemService<AccessibilityManager>()?.isTouchExplorationEnabled == true

        /** Page Paramètres > Personnaliser */
        @JvmStatic
        fun openCustomize(context: Context) = context.startActivity(
            Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_KMS_CUSTOMIZE, true)
        )
    }
}
