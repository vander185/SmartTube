package org.schabi.newpipe.settings

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import org.schabi.newpipe.R
import org.schabi.newpipe.local.feed.KmsLanguages
import org.schabi.newpipe.local.feed.KmsReelsLoader
import org.schabi.newpipe.local.feed.KmsSuggestions
import org.schabi.newpipe.util.KmsTheme

/** KMS : page « Personnaliser » : couleurs de l'appli et menus. */
@Keep
class KmsCustomizeSettingsFragment : BasePreferenceFragment() {

    private class Choice(val key: String, val name: String, @ColorRes val color: Int)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResourceRegistry()
        val context = requireContext()
        val light = KmsTheme.currentBackground(context)?.key == KmsTheme.BACKGROUND_LIGHT

        val accent = KmsTheme.currentAccent(context)
        val accents = KmsTheme.ACCENTS.map {
            Choice(it.key, getString(it.nameRes), if (light) it.lightColor else it.darkColor)
        }
        setup("kms_pick_accent", getString(accent.nameRes)) {
            pickColor(R.string.kms_accent_title, accents, accent.key) { KmsTheme.setAccent(context, it) }
        }

        val background = KmsTheme.currentBackground(context)
        val backgrounds = KmsTheme.BACKGROUNDS.map { Choice(it.key, getString(it.nameRes), it.color) }
        setup("kms_pick_background", background?.let { getString(it.nameRes) }) {
            pickColor(R.string.kms_bg_title, backgrounds, background?.key) { KmsTheme.setBackground(context, it) }
        }

        setup("kms_reset_colors", null) {
            KmsTheme.reset(context)
            refresh()
        }

        showLanguages()
        setup("kms_pick_languages_first", null) { pickLanguages(true) }
        setup("kms_pick_languages_then", null) { pickLanguages(false) }
    }

    private fun names(languages: Set<String>): String = KmsLanguages.CHOICES.filter { it in languages }
        .joinToString(", ") { KmsLanguages.name(requireContext(), it) }
        .ifEmpty { getString(R.string.kms_languages_none) }

    private fun showLanguages() {
        val now = KmsSuggestions.languages(requireContext())
        findPreference<Preference>("kms_pick_languages_first")?.summary = names(now.first)
        findPreference<Preference>("kms_pick_languages_then")?.summary = names(now.then)
    }

    /** Langues proposées d'abord, ou ensuite (sans celles qui le sont déjà d'abord) */
    private fun pickLanguages(first: Boolean) {
        val context = requireContext()
        val now = KmsSuggestions.languages(context)
        val choices = KmsLanguages.CHOICES.filter { first || it !in now.first }
        val picked = (if (first) now.first else now.then).toMutableSet()
        AlertDialog.Builder(context)
            .setTitle(if (first) R.string.kms_languages_first else R.string.kms_languages_then)
            .setMultiChoiceItems(
                choices.map { KmsLanguages.name(context, it) }.toTypedArray(),
                BooleanArray(choices.size) { choices[it] in picked }
            ) { _, which, checked -> if (checked) picked.add(choices[which]) else picked.remove(choices[which]) }
            .setPositiveButton(R.string.ok) { _, _ ->
                if (first && picked.isEmpty()) {
                    Toast.makeText(context, R.string.kms_languages_one, Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                KmsLanguages.save(context, if (first) picked else now.first, if (first) now.then else picked)
                KmsSuggestions.languagesChanged(context)
                KmsReelsLoader.languagesChanged(context)
                showLanguages()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun setup(key: String, summary: String?, click: () -> Unit) {
        val preference = findPreference<Preference>(key) ?: return
        if (summary != null) preference.summary = summary
        preference.setOnPreferenceClickListener {
            click()
            true
        }
    }

    private fun pickColor(@StringRes title: Int, choices: List<Choice>, current: String?, save: (String) -> Unit) {
        val context = requireContext()
        val density = resources.displayMetrics.density
        val adapter = object : ArrayAdapter<String>(
            context,
            android.R.layout.simple_list_item_single_choice,
            choices.map { it.name }
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = super.getView(position, convertView, parent) as TextView
                val dot = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ContextCompat.getColor(context, choices[position].color))
                    setStroke((1.5f * density).toInt(), 0xFF9E9E9E.toInt())
                    setSize((28 * density).toInt(), (28 * density).toInt())
                }
                row.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null)
                row.compoundDrawablePadding = (16 * density).toInt()
                return row
            }
        }
        AlertDialog.Builder(context)
            .setTitle(title)
            .setSingleChoiceItems(adapter, choices.indexOfFirst { it.key == current }) { dialog, which ->
                dialog.dismiss()
                if (choices[which].key != current) {
                    save(choices[which].key)
                    refresh()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Redessine tout de suite la page avec les nouvelles couleurs */
    private fun refresh() {
        activity?.let { ActivityCompat.recreate(it) }
    }
}
