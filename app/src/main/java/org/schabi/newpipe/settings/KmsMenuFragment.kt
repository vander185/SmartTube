package org.schabi.newpipe.settings

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.Keep
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.Collections
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.DialogEditTextBinding
import org.schabi.newpipe.local.feed.KmsMenu
import org.schabi.newpipe.util.ThemeHelper

/** KMS : choisir, ranger et ajouter des boutons du menu horizontal. */
@Keep
class KmsMenuFragment : Fragment() {
    private val entries = ArrayList<KmsMenu.Entry>()
    private val adapter = Adapter()
    private lateinit var touchHelper: ItemTouchHelper

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entries.addAll(KmsMenu.load(requireContext()))
        setHasOptionsMenu(true)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_choose_tabs, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<TextView>(R.id.helpTextView).setText(R.string.kms_menu_help)
        val list = view.findViewById<RecyclerView>(R.id.selectedTabs)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        // place pour que le bouton « + » ne cache pas la dernière ligne
        list.clipToPadding = false
        list.setPadding(0, 0, 0, (88 * resources.displayMetrics.density).toInt())
        touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun onMove(
                recyclerView: RecyclerView,
                source: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = source.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from < 0 || to < 0) return false
                Collections.swap(entries, from, to)
                adapter.notifyItemMoved(from, to)
                save()
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
        })
        touchHelper.attachToRecyclerView(list)
        view.findViewById<FloatingActionButton>(R.id.addTabsButton).apply {
            contentDescription = getString(R.string.kms_menu_add)
            backgroundTintList = ColorStateList.valueOf(ThemeHelper.resolveColorFromAttr(context, R.attr.kmsAccent))
            imageTintList = ColorStateList.valueOf(ThemeHelper.resolveColorFromAttr(context, R.attr.kmsOnAccent))
            setOnClickListener { askNewButton() }
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeHelper.setTitleToAppCompatActivity(activity, getString(R.string.kms_menu_title))
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        inflater.inflate(R.menu.menu_chooser_fragment, menu)
        menu.findItem(R.id.menu_item_restore_default).setOnMenuItemClickListener {
            askRestore()
            true
        }
    }

    private fun save() {
        context?.let { KmsMenu.save(it, entries) }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun askRestore() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.restore_defaults)
            .setMessage(R.string.restore_defaults_confirmation)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                KmsMenu.reset(requireContext())
                entries.clear()
                entries.addAll(KmsMenu.load(requireContext()))
                adapter.notifyDataSetChanged()
            }
            .show()
    }

    private fun askNewButton() {
        val binding = DialogEditTextBinding.inflate(layoutInflater)
        binding.dialogEditText.setHint(R.string.kms_menu_add_hint)
        binding.dialogEditText.filters = arrayOf(InputFilter.LengthFilter(30))
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.kms_menu_add)
            .setView(binding.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                addButton(binding.dialogEditText.text.toString().trim())
            }
            .show()
    }

    private fun addButton(text: String) {
        if (text.isEmpty()) return
        if (entries.any { KmsMenu.label(requireContext(), it.id).equals(text, ignoreCase = true) }) {
            Toast.makeText(requireContext(), R.string.kms_menu_add_exists, Toast.LENGTH_SHORT).show()
            return
        }
        // juste après « Tous », pour le voir tout de suite dans le menu
        val position = entries.indexOfFirst { it.id == KmsMenu.ALL } + 1
        entries.add(position, KmsMenu.Entry(KmsMenu.customId(text)))
        adapter.notifyItemInserted(position)
        save()
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = entries.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.kms_menu_item, parent, false))

        @SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = entries[position]
            holder.check.setOnCheckedChangeListener(null)
            holder.check.text = KmsMenu.label(holder.itemView.context, entry.id)
            holder.check.isChecked = entry.visible
            holder.check.isEnabled = entry.id != KmsMenu.ALL
            holder.check.setOnCheckedChangeListener { _, checked ->
                entry.visible = checked
                save()
            }
            holder.delete.visibility = if (KmsMenu.isCustom(entry.id)) View.VISIBLE else View.GONE
            holder.delete.setOnClickListener {
                val index = entries.indexOf(entry)
                if (index >= 0) {
                    entries.removeAt(index)
                    notifyItemRemoved(index)
                    save()
                }
            }
            holder.handle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    touchHelper.startDrag(holder)
                    true
                } else {
                    false
                }
            }
        }
    }

    private class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val check: CheckBox = view.findViewById(R.id.kms_menu_check)
        val delete: View = view.findViewById(R.id.kms_menu_delete)
        val handle: View = view.findViewById(R.id.kms_menu_handle)
    }
}
