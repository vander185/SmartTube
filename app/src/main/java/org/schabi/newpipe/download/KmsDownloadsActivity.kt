package org.schabi.newpipe.download

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.text.InputFilter
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.Log
import android.util.LruCache
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.util.concurrent.Executors
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.ActivityKmsDownloadsBinding
import org.schabi.newpipe.databinding.DialogEditTextBinding
import org.schabi.newpipe.databinding.KmsDownloadItemBinding
import org.schabi.newpipe.local.feed.KmsMenuEditor
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.views.KmsDragSort
import org.schabi.newpipe.views.addKmsChip
import us.shandian.giga.service.DownloadManager
import us.shandian.giga.service.DownloadManagerService
import us.shandian.giga.service.DownloadManagerService.DownloadManagerBinder

/** KMS : page « Vidéos KMS » : toutes les vidéos téléchargées, à trier et à ranger par catégories. */
class KmsDownloadsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityKmsDownloadsBinding
    private val adapter = Adapter()
    private val disposables = CompositeDisposable()
    private val previewScheduler = Schedulers.from(Executors.newFixedThreadPool(2))
    private val previews = LruCache<String, KmsDownloads.Preview>(60)

    private var binder: DownloadManagerBinder? = null
    private var loading: Disposable? = null
    private var items: List<KmsDownloads.Item> = emptyList()
    private var shown: List<KmsDownloads.Item> = emptyList()
    private val selected = LinkedHashSet<String>()
    private var shownCategories: List<String> = emptyList() // dans l'ordre de la rangée
    private var filter: String? = null // null = toutes, NOT_SORTED = sans catégorie
    private var playKey: String? = null // vidéo touchée dans le widget

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            binder = (service as DownloadManagerBinder).also {
                it.addMissionEventListener(missionListener)
                it.clearDownloadNotifications()
            }
            reload()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            binder = null
        }
    }

    private val missionListener = Handler.Callback {
        reload() // téléchargement commencé, fini, arrêté ou en erreur
        true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setDayNightMode(this)
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        filter = savedInstanceState?.getString(STATE_FILTER)
        if (savedInstanceState == null) playKey = intent.getStringExtra(EXTRA_PLAY)

        binding = ActivityKmsDownloadsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbarLayout.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.kmsDlList.layoutManager = LinearLayoutManager(this)
        binding.kmsDlList.adapter = adapter
        binding.kmsDlSort.setOnClickListener { askSort() }
        binding.kmsDlRunning.setOnClickListener { startActivity(Intent(this, DownloadActivity::class.java)) }
        onBackPressedDispatcher.addCallback(this) {
            if (selected.isNotEmpty()) {
                clearSelection()
            } else {
                finish()
            }
        }
        updateTitle()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        playKey = intent.getStringExtra(EXTRA_PLAY) ?: return
        playAsked()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_FILTER, filter)
    }

    override fun onStart() {
        super.onStart()
        bindService(Intent(this, DownloadManagerService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        super.onStop()
        binder?.removeMissionEventListener(missionListener)
        binder = null
        unbindService(connection)
    }

    override fun onDestroy() {
        disposables.dispose()
        previewScheduler.shutdown()
        super.onDestroy()
    }

    // --- Contenu ---

    private fun reload() {
        val manager = binder?.downloadManager ?: return
        val pending = manager.pendingMissionsCount
        binding.kmsDlRunning.isVisible = pending > 0
        binding.kmsDlRunning.text = resources.getQuantityString(R.plurals.kms_dl_running, pending, pending)

        val missions = manager.finishedMissions
        loading?.dispose()
        loading = Single.fromCallable { KmsDownloads.items(applicationContext, missions) }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ list ->
                items = list
                selected.retainAll(list.map { it.key }.toSet())
                showItems()
                playAsked()
            }, { Log.e(TAG, "reload", it) })
            .also { disposables.add(it) }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun showItems() {
        val categories = KmsDownloads.categories(this)
        if (filter != null && filter != NOT_SORTED && filter !in categories) filter = null
        val notSorted = items.count { it.category == null }
        if (filter == NOT_SORTED && (notSorted == 0 || categories.isEmpty())) filter = null
        shown = when (filter) {
            null -> items
            NOT_SORTED -> items.filter { it.category == null }
            else -> items.filter { it.category == filter }
        }
        showChips(categories, notSorted)
        binding.kmsDlCount.text = if (shown.isEmpty()) {
            ""
        } else {
            resources.getQuantityString(R.plurals.kms_dl_count, shown.size, shown.size) + " • " +
                Formatter.formatShortFileSize(this, shown.sumOf { it.mission.length })
        }
        binding.kmsDlSort.setText(KmsDownloads.sort(this).label)
        binding.kmsDlSort.isVisible = items.size > 1
        binding.kmsDlEmpty.isVisible = shown.isEmpty()
        binding.kmsDlEmpty.setText(if (items.isEmpty()) R.string.kms_dl_empty else R.string.kms_dl_empty_category)
        adapter.notifyDataSetChanged()
        updateTitle()
    }

    private fun showChips(categories: List<String>, notSorted: Int) {
        if (drag.isDragging) return // un téléchargement vient de finir : la rangée sera refaite ensuite
        shownCategories = categories
        binding.kmsDlChips.removeAllViews()
        chip(getString(R.string.kms_chip_all), filter == null) { choose(null) }
        categories.forEach { name ->
            val count = items.count { it.category == name }
            chip("$name ($count)", filter == name) { choose(name) }
        }
        if (categories.isNotEmpty() && notSorted > 0) {
            chip(getString(R.string.kms_dl_not_sorted) + " ($notSorted)", filter == NOT_SORTED) { choose(NOT_SORTED) }
        }
        chip("+ " + getString(R.string.kms_dl_category), false) { askCategoryName(null) { choose(it) } }
        drag.attach()
    }

    /** Appui long sur une catégorie : on la glisse où on veut, ou on la relâche pour ses options. */
    private val drag by lazy {
        KmsDragSort(
            binding.kmsDlChipsScroll,
            binding.kmsDlChips,
            object : KmsDragSort.Listener {
                // « Tous » reste devant ; « À ranger » et « + Catégorie » restent à la fin
                override fun canMove(index: Int) = index in 1..shownCategories.size

                override fun onMoved(from: Int, to: Int) {
                    KmsDownloads.moveCategory(this@KmsDownloadsActivity, from - 1, to - 1)
                    showItems()
                }

                override fun onHold(index: Int, view: View) {
                    shownCategories.getOrNull(index - 1)?.let { askCategory(it, index, view) }
                }
            }
        )
    }

    private fun chip(label: String, chosen: Boolean, action: () -> Unit) {
        binding.kmsDlChips.addKmsChip(label, chosen, action)
    }

    private fun choose(category: String?) {
        filter = category
        selected.clear()
        showItems()
        binding.kmsDlList.scrollToPosition(0)
    }

    /** Après un changement de catégorie ou de tri */
    private fun changed() {
        selected.clear()
        reload()
        KmsDownloadsWidget.refresh(this)
    }

    // --- Lire ---

    private fun playAsked() {
        val key = playKey ?: return
        if (items.isEmpty()) return // liste pas encore lue
        playKey = null
        items.firstOrNull { it.key == key }?.let(::play)
            ?: Toast.makeText(this, R.string.missing_file, Toast.LENGTH_SHORT).show()
    }

    private fun play(item: KmsDownloads.Item) = start { KmsDownloads.viewIntent(this, item) }

    private fun start(intent: () -> Intent) {
        try {
            startActivity(intent())
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "start", e)
            Toast.makeText(this, R.string.kms_dl_no_player, Toast.LENGTH_LONG).show()
        } catch (e: IllegalArgumentException) { // fichier que l'on ne peut pas partager
            Log.w(TAG, "start", e)
            Toast.makeText(this, R.string.general_error, Toast.LENGTH_LONG).show()
        }
    }

    // --- Trier et ranger ---

    private fun askSort() {
        val sorts = KmsDownloads.Sort.entries
        AlertDialog.Builder(this)
            .setTitle(R.string.kms_dl_sort)
            .setSingleChoiceItems(
                sorts.map { getString(it.label) }.toTypedArray(),
                sorts.indexOf(KmsDownloads.sort(this))
            ) { dialog, which ->
                KmsDownloads.setSort(this, sorts[which])
                dialog.dismiss()
                changed()
                binding.kmsDlList.scrollToPosition(0)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askMove(keys: List<String>) {
        val categories = KmsDownloads.categories(this)
        val labels = categories + getString(R.string.kms_dl_no_category) + ("+ " + getString(R.string.kms_dl_new_category))
        AlertDialog.Builder(this)
            .setTitle(R.string.kms_dl_move)
            .setItems(labels.toTypedArray()) { _, which ->
                when {
                    which < categories.size -> move(keys, categories[which])
                    which == categories.size -> move(keys, null)
                    else -> askCategoryName(null) { move(keys, it) }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun move(keys: List<String>, category: String?) {
        KmsDownloads.setCategory(this, keys, category)
        if (category != null) {
            Toast.makeText(this, getString(R.string.kms_dl_moved, category), Toast.LENGTH_SHORT).show()
        }
        changed()
    }

    /** Nom d'une nouvelle catégorie, ou nouveau nom de [old] */
    private fun askCategoryName(old: String?, done: (String) -> Unit) {
        val input = DialogEditTextBinding.inflate(layoutInflater)
        input.dialogEditText.setHint(R.string.kms_dl_category_hint)
        input.dialogEditText.filters = arrayOf(InputFilter.LengthFilter(30))
        old?.let {
            input.dialogEditText.setSelectAllOnFocus(true) // taper remplace l'ancien nom
            input.dialogEditText.setText(it)
        }
        AlertDialog.Builder(this)
            .setTitle(if (old == null) R.string.kms_dl_new_category else R.string.rename)
            .setView(input.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.dialogEditText.text.toString().trim()
                when {
                    name.isEmpty() -> Unit
                    old == null -> done(KmsDownloads.addCategory(this, name))
                    KmsDownloads.renameCategory(this, old, name) -> done(name)
                    else -> Toast.makeText(this, R.string.kms_dl_category_exists, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    /** Options d'une catégorie, [index] étant sa place dans la rangée */
    private fun askCategory(name: String, index: Int, anchor: View) {
        PopupMenu(this, anchor).apply {
            if (KmsMenuEditor.needsMoveButtons(anchor)) {
                if (index > 1) menu.add(0, 1, 0, R.string.kms_move_before)
                if (index < shownCategories.size) menu.add(0, 2, 1, R.string.kms_move_after)
            }
            menu.add(0, 3, 2, R.string.rename)
            menu.add(0, 4, 3, R.string.kms_dl_category_delete)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1, 2 -> {
                        val to = if (it.itemId == 1) index - 1 else index + 1
                        KmsDownloads.moveCategory(this@KmsDownloadsActivity, index - 1, to - 1)
                        showItems()
                    }
                    3 -> askCategoryName(name) { new ->
                        if (filter == name) filter = new
                        changed()
                    }
                    4 -> askCategoryDelete(name)
                }
                true
            }
        }.show()
    }

    private fun askCategoryDelete(name: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.kms_dl_category_delete)
            .setMessage(getString(R.string.kms_dl_category_delete_message, name))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                KmsDownloads.removeCategory(this, name)
                changed()
            }
            .show()
    }

    private fun askDelete(list: List<KmsDownloads.Item>) {
        if (list.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle(resources.getQuantityString(R.plurals.kms_dl_delete_title, list.size, list.size))
            .setMessage(R.string.kms_dl_delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> delete(list) }
            .show()
    }

    private fun delete(list: List<KmsDownloads.Item>) {
        val manager: DownloadManager = binder?.downloadManager ?: return
        val app = applicationContext
        // pas annulé si on quitte la page : la suppression doit aller au bout
        Single.fromCallable {
            // on garde dans la liste une vidéo dont le fichier n'a pas pu être supprimé
            val done = list.filter { it.mission.delete() || !it.mission.storage.existsAsFile() }
            done.forEach { manager.deleteMission(it.mission, false) }
            KmsDownloads.forget(app, done.map { it.key })
            KmsDownloadsWidget.refresh(app)
            list.size - done.size
        }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ failed ->
                if (failed > 0) Toast.makeText(app, R.string.kms_dl_delete_error, Toast.LENGTH_LONG).show()
                if (!isDestroyed) reload()
            }, { Log.e(TAG, "delete", it) })
        selected.clear()
        updateTitle()
    }

    // --- Sélection et menu du haut ---

    private fun selectedItems() = items.filter { it.key in selected }

    @SuppressLint("NotifyDataSetChanged")
    private fun clearSelection() {
        selected.clear()
        adapter.notifyDataSetChanged()
        updateTitle()
    }

    private fun toggle(position: Int) {
        val key = shown.getOrNull(position)?.key ?: return
        if (!selected.remove(key)) selected.add(key)
        adapter.notifyItemChanged(position)
        updateTitle()
    }

    private fun updateTitle() {
        supportActionBar?.title = if (selected.isEmpty()) {
            getString(R.string.kms_dl_title)
        } else {
            resources.getQuantityString(R.plurals.kms_dl_selected, selected.size, selected.size)
        }
        invalidateOptionsMenu()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.kms_downloads, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.setGroupVisible(R.id.kms_dl_group_selection, selected.isNotEmpty())
        menu.setGroupVisible(R.id.kms_dl_group_page, selected.isEmpty())
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> onBackPressedDispatcher.onBackPressed()
            R.id.kms_dl_move -> askMove(selected.toList())
            R.id.kms_dl_share -> start { KmsDownloads.shareIntent(this, selectedItems()) }
            R.id.kms_dl_delete -> askDelete(selectedItems())
            R.id.kms_dl_pin -> if (!KmsDownloadsWidget.pin(this)) {
                Toast.makeText(this, R.string.kms_dl_pin_impossible, Toast.LENGTH_LONG).show()
            }
            R.id.kms_dl_manage -> startActivity(Intent(this, DownloadActivity::class.java))
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    // --- Lignes ---

    private fun showMenu(anchor: View, item: KmsDownloads.Item) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.kms_dl_play)
            menu.add(0, 2, 1, R.string.kms_dl_move)
            if (!item.mission.source.isNullOrEmpty()) menu.add(0, 3, 2, R.string.kms_dl_source)
            menu.add(0, 4, 3, R.string.share)
            menu.add(0, 5, 4, R.string.delete)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> play(item)
                    2 -> askMove(listOf(item.key))
                    3 -> openSource(item)
                    4 -> start { KmsDownloads.shareIntent(this@KmsDownloadsActivity, listOf(item)) }
                    5 -> askDelete(listOf(item))
                }
                true
            }
        }.show()
    }

    private fun openSource(item: KmsDownloads.Item) {
        try {
            startActivity(NavigationHelper.getIntentByLink(this, item.mission.source))
        } catch (e: Exception) {
            Log.w(TAG, "source", e)
            Toast.makeText(this, R.string.general_error, Toast.LENGTH_SHORT).show()
        }
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = shown.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val holder = Holder(KmsDownloadItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))
            holder.itemView.setOnClickListener {
                val position = holder.bindingAdapterPosition
                if (selected.isNotEmpty()) toggle(position) else shown.getOrNull(position)?.let(::play)
            }
            holder.itemView.setOnLongClickListener {
                toggle(holder.bindingAdapterPosition)
                true
            }
            holder.views.kmsDlMore.setOnClickListener { view ->
                shown.getOrNull(holder.bindingAdapterPosition)?.let { showMenu(view, it) }
            }
            return holder
        }

        override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(shown[position])

        override fun onViewRecycled(holder: Holder) {
            holder.task?.dispose()
            holder.task = null
        }
    }

    private inner class Holder(val views: KmsDownloadItemBinding) : RecyclerView.ViewHolder(views.root) {
        var task: Disposable? = null

        fun bind(item: KmsDownloads.Item) {
            val isSelected = item.key in selected
            views.root.isActivated = isSelected
            views.kmsDlCheck.isVisible = isSelected
            views.kmsDlMore.isInvisible = selected.isNotEmpty()
            views.kmsDlName.text = item.title
            views.kmsDlMeta.text = listOf(
                item.channel,
                Formatter.formatShortFileSize(itemView.context, item.mission.length),
                DateUtils.getRelativeTimeSpanString(
                    item.mission.timestamp, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
                )
            ).filter { it.isNotEmpty() }.joinToString(" • ")
            views.kmsDlItemCategory.isVisible = item.category != null && filter == null
            views.kmsDlItemCategory.text = item.category

            task?.dispose()
            task = null
            val known = previews.get(item.key)
            showPreview(known, item)
            if (known == null) {
                task = Single.fromCallable { KmsDownloads.preview(applicationContext, item) }
                    .subscribeOn(previewScheduler)
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe({
                        previews.put(item.key, it)
                        showPreview(it, item)
                    }, { Log.w(TAG, "preview", it) })
                    .also { disposables.add(it) }
            }
        }

        private fun showPreview(preview: KmsDownloads.Preview?, item: KmsDownloads.Item) {
            views.kmsDlThumb.setImageBitmap(preview?.bitmap)
            views.kmsDlThumbIcon.isVisible = preview?.bitmap == null
            views.kmsDlThumbIcon.setImageResource(if (item.isAudio) R.drawable.ic_headset else R.drawable.ic_play_arrow)
            val seconds = preview?.seconds ?: 0L
            views.kmsDlDuration.isVisible = seconds > 0
            views.kmsDlDuration.text = Localization.getDurationString(seconds)
        }
    }

    companion object {
        private const val TAG = "KmsDownloadsActivity"
        private const val STATE_FILTER = "filter"
        private const val NOT_SORTED = "\u0000"
        const val EXTRA_PLAY = "kms_play"

        @JvmStatic
        fun open(activity: Activity) = activity.startActivity(Intent(activity, KmsDownloadsActivity::class.java))
    }
}
