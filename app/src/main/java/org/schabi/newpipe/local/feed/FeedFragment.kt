/*
 * Copyright 2019 Mauricio Colli <mauriciocolli@outlook.com>
 * FeedFragment.kt is part of NewPipe
 *
 * License: GPL-3.0+
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package org.schabi.newpipe.local.feed

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.Parcelable
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.evernote.android.state.State
import com.xwray.groupie.GroupieAdapter
import com.xwray.groupie.Item
import com.xwray.groupie.OnItemClickListener
import com.xwray.groupie.OnItemLongClickListener
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.schedulers.Schedulers
import java.time.OffsetDateTime
import java.util.function.Consumer
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.databinding.FragmentFeedBinding
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.ErrorUtil
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.utils.Utils.isNullOrEmpty
import org.schabi.newpipe.fragments.BaseStateFragment
import org.schabi.newpipe.info_list.ItemViewMode
import org.schabi.newpipe.info_list.dialog.InfoItemDialog
import org.schabi.newpipe.ktx.animate
import org.schabi.newpipe.ktx.animateHideRecyclerViewAllowingScrolling
import org.schabi.newpipe.ktx.slideUp
import org.schabi.newpipe.local.feed.item.StreamItem
import org.schabi.newpipe.local.feed.service.FeedLoadService
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.player.playqueue.SinglePlayQueue
import org.schabi.newpipe.util.DeviceUtils
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.ThemeHelper.getGridSpanCountStreams
import org.schabi.newpipe.util.ThemeHelper.getItemViewMode
import org.schabi.newpipe.util.ThemeHelper.resolveDrawable
import org.schabi.newpipe.util.ThemeHelper.shouldUseGridLayout
import org.schabi.newpipe.views.KmsDragSort

class FeedFragment : BaseStateFragment<FeedState>() {
    private var _feedBinding: FragmentFeedBinding? = null
    private val feedBinding get() = _feedBinding!!

    private val disposables = CompositeDisposable()

    private lateinit var viewModel: FeedViewModel

    @State
    @JvmField
    var listState: Parcelable? = null

    private var groupId = FeedGroupEntity.GROUP_ALL_ID
    private var groupName = ""
    private var oldestSubscriptionUpdate: OffsetDateTime? = null

    private lateinit var groupAdapter: GroupieAdapter

    private var onSettingsChangeListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var updateListViewModeOnResume = false
    private var isRefreshing = false
    private var kmsAutoRefreshDone = false // KMS : mise à jour automatique faite une fois par ouverture

    // KMS : rangée de Reels en haut + menu horizontal de filtres (comme YouTube)
    private lateinit var kmsReels: KmsReelsHeaderAdapter
    private var kmsReelsTask: io.reactivex.rxjava3.disposables.Disposable? = null
    private var kmsLine: ObjectAnimator? = null
    private var kmsLastState: FeedState.LoadedState? = null
    private var kmsSuggestionsTask: io.reactivex.rxjava3.disposables.Disposable? = null
    private var kmsSuggestionsOn = true
    private var kmsSuggestionsShown = -1 // numéro du rangement affiché, voir KmsSuggestions.version
    private var kmsChip = 0
    private var kmsMenuRaw = "" // menu horizontal affiché, pour le refaire s'il a été personnalisé
    private val kmsChipViews = ArrayList<TextView>()
    private val kmsMenuEditor by lazy {
        KmsMenuEditor(requireContext()) {
            if (_feedBinding != null) {
                val before = kmsChip
                kmsSetupChips()
                if (kmsChip != before) kmsApplyFilter()
            }
        }
    }

    private var lastNewItemsCount = 0

    // KMS : une liste plus récente attend que la personne ait fini de parcourir celle qui est à l'écran
    private var kmsWaiting = false
    private var kmsWaitingSince: OffsetDateTime? = null
    private var kmsShowNow = false // le changement vient d'elle : pas d'attente
    private var kmsFilled = false // des vidéos ont été mises dans l'écran actuel
    private var kmsLanguagesShown = "" // langues préférées, voir KmsLanguages

    init {
        setHasOptionsMenu(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        groupId = arguments?.getLong(KEY_GROUP_ID, FeedGroupEntity.GROUP_ALL_ID)
            ?: FeedGroupEntity.GROUP_ALL_ID
        groupName = arguments?.getString(KEY_GROUP_NAME) ?: ""

        onSettingsChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (getString(R.string.list_view_mode_key).equals(key)) {
                updateListViewModeOnResume = true
            }
        }
        PreferenceManager.getDefaultSharedPreferences(activity)
            .registerOnSharedPreferenceChangeListener(onSettingsChangeListener)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_feed, container, false)
    }

    override fun onViewCreated(rootView: View, savedInstanceState: Bundle?) {
        // super.onViewCreated() calls initListeners() which require the binding to be initialized
        _feedBinding = FragmentFeedBinding.bind(rootView)
        super.onViewCreated(rootView, savedInstanceState)

        val factory = FeedViewModel.getFactory(requireContext(), groupId)
        viewModel = ViewModelProvider(this, factory)[FeedViewModel::class.java]
        viewModel.stateLiveData.observe(viewLifecycleOwner) { it?.let(::handleResult) }

        groupAdapter = GroupieAdapter().apply {
            setOnItemClickListener(listenerStreamItem)
            setOnItemLongClickListener(listenerStreamItem)
        }

        feedBinding.itemsList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                // Check if we scrolled to the top
                if (newState == RecyclerView.SCROLL_STATE_IDLE &&
                    !recyclerView.canScrollVertically(-1)
                ) {
                    if (tryGetNewItemsLoadedButton()?.isVisible == true) {
                        hideNewItemsLoaded(true)
                    }
                    if (kmsWaiting) kmsShowList(kmsWaitingSince)
                }
            }
        })

        if (groupId == FeedGroupEntity.GROUP_ALL_ID) KmsSuggestions.prepare(requireContext())
        kmsReels = KmsReelsHeaderAdapter { item, all ->
            val index = all.indexOf(item).coerceAtLeast(0)
            NavigationHelper.openVideoDetailFragment(
                requireContext(), fm, item.serviceId, item.url, item.name,
                SinglePlayQueue(all, index), false
            )
        }
        feedBinding.itemsList.adapter = ConcatAdapter(kmsReels, groupAdapter)
        kmsFilled = false
        kmsLanguagesShown = KmsLanguages.saved(requireContext())
        setupListViewMode()
        kmsSetupChips()
    }

    // KMS : menu horizontal de filtres (ordre et choix : Paramètres > Personnaliser)
    private fun kmsSetupChips() {
        val box = feedBinding.kmsChips
        box.removeAllViews()
        kmsChipViews.clear()
        kmsMenuRaw = KmsMenu.raw(requireContext())
        val entries = KmsMenu.load(requireContext()).filter { it.visible }
        // le filtre ouvert a été enlevé du menu : retour à « Tous »
        if (entries.none { KMS_FILTERS[it.id] == kmsChip }) kmsChip = 0
        val d = resources.displayMetrics.density
        entries.forEach { entry ->
            val filter = KMS_FILTERS[entry.id]
            val chip = TextView(requireContext()).apply {
                text = KmsMenu.label(context, entry)
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(androidx.appcompat.content.res.AppCompatResources.getColorStateList(context, R.color.kms_chip_text))
                setBackgroundResource(R.drawable.kms_chip_bg)
                setPadding((14 * d).toInt(), (7 * d).toInt(), (14 * d).toInt(), (7 * d).toInt())
                tag = filter
                isSelected = filter == kmsChip
                isClickable = true
                isFocusable = true
                setOnClickListener { kmsChipClicked(entry.id) }
            }
            val lp = android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = (8 * d).toInt()
            box.addView(chip, lp)
            kmsChipViews.add(chip)
        }
        KmsDragSort(feedBinding.kmsChipsScroll, box, kmsMenuEditor).attach()
    }

    private fun kmsChipClicked(id: String) {
        val filter = KMS_FILTERS[id]
        val query = KMS_QUERIES[id]
        when {
            filter != null -> {
                kmsChip = filter
                kmsChipViews.forEach { v -> v.isSelected = v.tag == filter }
                kmsApplyFilter()
            }
            id == KmsMenu.DOWNLOADED -> NavigationHelper.openDownloads(requireActivity())
            id == KmsMenu.SAVED -> kmsOpenSaved()
            id == KmsMenu.CUSTOMIZE -> KmsMenuEditor.openCustomize(requireContext())
            else -> NavigationHelper.openSearchFragment(
                fm,
                org.schabi.newpipe.util.ServiceHelper.getSelectedServiceId(requireContext()),
                if (query != null) getString(query) else KmsMenu.customText(id)
            )
        }
    }

    /** KMS : ouvre la liste des vidéos enregistrées avec le signet */
    private fun kmsOpenSaved() {
        disposables.add(
            org.schabi.newpipe.local.playlist.KmsSaved.playlistId(requireContext()).subscribe({ id ->
                if (!isAdded || fm.isStateSaved) return@subscribe
                if (id < 0) {
                    android.widget.Toast.makeText(requireContext(), R.string.kms_saved_empty, android.widget.Toast.LENGTH_LONG).show()
                } else {
                    NavigationHelper.openLocalPlaylistFragment(fm, id, getString(R.string.kms_chip_saved))
                }
            }, { android.util.Log.e("KmsSaved", "open", it) })
        )
    }

    private fun kmsIsLive(item: StreamItem): Boolean {
        val t = item.streamWithState.stream.streamType
        return t == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM ||
            t == org.schabi.newpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM
    }

    /** KMS : vidéo ou direct annoncé, pas encore sorti */
    private fun kmsIsUpcoming(item: StreamItem): Boolean =
        item.streamWithState.stream.uploadDate?.isAfter(OffsetDateTime.now()) == true

    /**
     * KMS : filtre les vidéos selon le choix du menu horizontal.
     * L'accueil (« Tous ») ne montre pas les directs : sans date de publication, ils passaient avant
     * toutes les vidéos. Ils restent dans « En direct ».
     */
    private fun kmsFilter(items: List<StreamItem>): List<StreamItem> = when (kmsChip) {
        1 -> emptyList() // Reels : seulement la grille de Reels
        2 -> items.filter { !kmsIsLive(it) }
        3 -> items.filter { kmsIsLive(it) }
        4 -> items.filter { !kmsIsLive(it) && (it.streamWithState.stateProgressMillis ?: 0L) <= 0L }
        else -> kmsWithSuggestions(items.filter { !kmsIsLive(it) && !kmsIsUpcoming(it) })
    }

    /** KMS : « Tous » : ce que la personne regarde d'habitude d'abord, voir KmsSuggestions */
    private fun kmsWithSuggestions(items: List<StreamItem>): List<StreamItem> =
        if (groupId == FeedGroupEntity.GROUP_ALL_ID && KmsSuggestions.enabled(requireContext())) {
            kmsSuggestionsShown = KmsSuggestions.version
            KmsSuggestions.mix(items, kmsItemVersion())
        } else {
            items
        }

    private fun kmsItemVersion(): StreamItem.ItemVersion = when (getItemViewMode(requireContext())) {
        ItemViewMode.GRID -> StreamItem.ItemVersion.GRID
        ItemViewMode.CARD -> StreamItem.ItemVersion.CARD
        else -> StreamItem.ItemVersion.NORMAL
    }

    /** KMS : cherche de nouvelles suggestions (une fois par heure, ou en tirant pour actualiser) */
    private fun kmsLoadSuggestions(force: Boolean) {
        kmsSuggestionsOn = KmsSuggestions.enabled(requireContext())
        if (groupId != FeedGroupEntity.GROUP_ALL_ID || !kmsSuggestionsOn) return
        if (kmsSuggestionsTask?.isDisposed == false) return // déjà en cours
        kmsSuggestionsTask = KmsSuggestions.load(requireContext(), force)
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { kmsShowSuggestions() },
                { Log.e(TAG, "KMS: could not load suggestions", it) }
            )
    }

    /** KMS : ajoute (ou enlève) les suggestions */
    private fun kmsShowSuggestions() {
        if (_feedBinding == null || kmsChip != 0) return
        if (kmsSuggestionsOn && kmsSuggestionsShown == KmsSuggestions.version) return // déjà affichées
        kmsShowList(null)
        kmsSomethingArrived()
    }

    private fun kmsApplyFilter() {
        if (_feedBinding == null || !::kmsReels.isInitialized) return
        kmsReels.visible = kmsChip == 0 || kmsChip == 1
        kmsReels.gridMode = kmsChip == 1
        kmsShowNow = true
        kmsShowList(null)
        feedBinding.itemsList.scrollToPosition(0)
    }

    /**
     * KMS : met la liste à jour. Si la personne est en train de la parcourir, rien ne bouge sous son doigt :
     * un bouton propose les nouvelles vidéos, et elles s'affichent aussi dès qu'elle revient tout en haut.
     *
     * @param since met en valeur les vidéos plus récentes
     */
    private fun kmsShowList(since: OffsetDateTime?) {
        val state = kmsLastState ?: return
        val items = kmsFilter(state.items)
        val scrolled = feedBinding.itemsList.canScrollVertically(-1)
        if (scrolled && !kmsShowNow && groupAdapter.itemCount > 0) {
            kmsWaiting = true
            kmsWaitingSince = kmsWaitingSince ?: since
            val shown = (0 until groupAdapter.itemCount)
                .mapNotNullTo(HashSet()) { (groupAdapter.getItem(it) as? StreamItem)?.streamWithState?.stream?.url }
            if (items.any { it.streamWithState.stream.url !in shown }) showNewItemsLoaded()
            return
        }
        kmsShowNow = false
        kmsWaiting = false
        kmsWaitingSince = null
        val atTop = !scrolled && groupAdapter.itemCount > 0
        groupAdapter.updateAsync(items, false) {
            if (_feedBinding == null) return@updateAsync
            since?.let { highlightNewItemsAfter(it) }
            // sinon, sans la rangée de Reels, les nouvelles vidéos arriveraient au-dessus de l'écran
            if (atTop) feedBinding.itemsList.scrollToPosition(0)
        }
    }

    /** KMS : ni vidéo, ni suggestion, ni Reel */
    private fun kmsHasNothing(): Boolean = kmsLastState?.items.isNullOrEmpty() && !kmsReels.hasReels() &&
        !(groupId == FeedGroupEntity.GROUP_ALL_ID && KmsSuggestions.hasSome(requireContext()))

    /** KMS : « rien à voir ici » s'efface quand des Reels ou des suggestions arrivent */
    private fun kmsSomethingArrived() {
        kmsShowSkeleton()
        if (emptyStateView?.isVisible == true && !kmsHasNothing()) hideLoading()
    }

    /** KMS : charge les Reels (une fois par heure, ou en tirant pour actualiser), voir KmsReelsLoader */
    private fun kmsLoadReels(items: List<StreamItem>, force: Boolean) {
        if (!::kmsReels.isInitialized) return
        if (!force && kmsReels.hasReels() && KmsReelsLoader.cached() != null) return
        KmsReelsHeaderAdapter.disposeQuietly(kmsReelsTask)
        if (!kmsReels.hasReels()) kmsReels.setLoading()
        // les chaînes qui viennent de publier une vidéo d'abord, celles qui sont en direct après
        val fromFeed = KmsReelsLoader.channelsFrom(items.sortedBy { kmsIsLive(it) })
        val channels = if (fromFeed.isNotEmpty()) Single.just(fromFeed) else KmsReelsLoader.channelsFromSubscriptions()
        val context = requireContext()
        var found = false
        kmsReelsTask = channels
            .flatMapObservable { KmsReelsLoader.load(context, it, force) }
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { list ->
                    if (_feedBinding != null && (list.isNotEmpty() || !found)) {
                        found = list.isNotEmpty()
                        kmsReels.setReels(list)
                        kmsSomethingArrived()
                    }
                },
                {
                    Log.e(TAG, "KMS: could not load Reels", it)
                    if (_feedBinding != null && !found) kmsReels.setReels(emptyList())
                }
            )
    }

    override fun onPause() {
        super.onPause()
        listState = feedBinding.itemsList.layoutManager?.onSaveInstanceState()
    }

    override fun onResume() {
        super.onResume()
        updateRelativeTimeViews()

        // KMS : le menu horizontal vient d'être personnalisé
        if (KmsMenu.raw(requireContext()) != kmsMenuRaw) {
            kmsSetupChips()
            kmsApplyFilter()
        }

        // KMS : langues changées dans Paramètres > Personnaliser
        val languages = KmsLanguages.saved(requireContext())
        if (languages != kmsLanguagesShown) {
            kmsLanguagesShown = languages
            kmsShowNow = true
            kmsLastState?.let { kmsLoadReels(it.items, true) }
            KmsReelsHeaderAdapter.disposeQuietly(kmsSuggestionsTask)
            kmsLoadSuggestions(true)
        }

        // KMS : suggestions activées ou coupées dans Paramètres > Personnaliser
        if (KmsSuggestions.enabled(requireContext()) != kmsSuggestionsOn) {
            kmsLoadSuggestions(false)
            kmsShowSuggestions()
        }

        if (groupName.isNotEmpty()) {
            activity?.supportActionBar?.subtitle = groupName
        }

        if (updateListViewModeOnResume) {
            updateListViewModeOnResume = false

            setupListViewMode()
            if (viewModel.stateLiveData.value != null) {
                kmsShowNow = true
                handleResult(viewModel.stateLiveData.value!!)
            }
        }
    }

    override fun onStop() {
        super.onStop()

        // Clear the activities' action bar subtitle when leaving the fragment to prevent
        // the feed group name from leaking into subsequent views. (#13366)
        if (activity?.supportActionBar?.subtitle == groupName) {
            activity?.supportActionBar?.subtitle = null
        }
    }

    private fun setupListViewMode() {
        // does everything needed to setup the layouts for grid or list modes
        groupAdapter.spanCount = if (shouldUseGridLayout(context)) getGridSpanCountStreams(context) else 1
        val spans = groupAdapter.spanCount
        feedBinding.itemsList.layoutManager = GridLayoutManager(requireContext(), spans).apply {
            // KMS : la rangée de Reels (en tête) prend toute la largeur
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val head = if (::kmsReels.isInitialized) kmsReels.itemCount else 0
                    return if (position < head) spans else groupAdapter.spanSizeLookup.getSpanSize(position - head)
                }
            }
        }
    }

    override fun initListeners() {
        super.initListeners()
        feedBinding.refreshRootView.setOnClickListener { reloadContent() }
        feedBinding.swipeRefreshLayout.setOnRefreshListener { reloadContent() }
        feedBinding.newItemsLoadedButton.setOnClickListener {
            hideNewItemsLoaded(true)
            if (kmsWaiting) {
                kmsShowNow = true
                kmsShowList(kmsWaitingSince)
            }
            feedBinding.itemsList.scrollToPosition(0)
        }
    }

    // /////////////////////////////////////////////////////////////////////////
    // Menu
    // /////////////////////////////////////////////////////////////////////////

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)

        activity.supportActionBar?.setDisplayShowTitleEnabled(true)
        // KMS : sur l'accueil, le logo est à la place du titre
        activity.supportActionBar?.title = if (useAsFrontPage) "" else getString(R.string.fragment_feed_title)
        activity.supportActionBar?.subtitle = groupName

        inflater.inflate(R.menu.menu_feed_fragment, menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.menu_item_feed_help) {
            val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())

            val usingDedicatedMethod = sharedPreferences
                .getBoolean(getString(R.string.feed_use_dedicated_fetch_method_key), false)
            val enableDisableButtonText = when {
                usingDedicatedMethod -> R.string.feed_use_dedicated_fetch_method_disable_button
                else -> R.string.feed_use_dedicated_fetch_method_enable_button
            }

            AlertDialog.Builder(requireContext())
                .setMessage(R.string.feed_use_dedicated_fetch_method_help_text)
                .setNeutralButton(enableDisableButtonText) { _, _ ->
                    sharedPreferences.edit {
                        putBoolean(getString(R.string.feed_use_dedicated_fetch_method_key), !usingDedicatedMethod)
                    }
                }
                .setPositiveButton(resources.getString(R.string.ok), null)
                .show()
            return true
        } else if (item.itemId == R.id.menu_item_feed_toggle_played_items) {
            showStreamVisibilityDialog()
        }

        return super.onOptionsItemSelected(item)
    }

    private fun showStreamVisibilityDialog() {
        val dialogItems = arrayOf(
            getString(R.string.feed_show_watched),
            getString(R.string.feed_show_partially_watched),
            getString(R.string.feed_show_upcoming)
        )

        val checkedDialogItems = booleanArrayOf(
            viewModel.getShowPlayedItemsFromPreferences(),
            viewModel.getShowPartiallyPlayedItemsFromPreferences(),
            viewModel.getShowFutureItemsFromPreferences()
        )

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.feed_hide_streams_title)
            .setMultiChoiceItems(dialogItems, checkedDialogItems) { _, which, isChecked ->
                checkedDialogItems[which] = isChecked
            }
            .setPositiveButton(R.string.ok) { _, _ ->
                kmsShowNow = true
                viewModel.setSaveShowPlayedItems(checkedDialogItems[0])
                viewModel.setSaveShowPartiallyPlayedItems(checkedDialogItems[1])
                viewModel.setSaveShowFutureItems(checkedDialogItems[2])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyOptionsMenu() {
        super.onDestroyOptionsMenu()
        if (
            (groupName != "") &&
            (activity?.supportActionBar?.subtitle == groupName)
        ) {
            activity?.supportActionBar?.subtitle = null
        }
    }

    override fun onDestroy() {
        disposables.dispose()
        if (onSettingsChangeListener != null) {
            PreferenceManager.getDefaultSharedPreferences(activity)
                .unregisterOnSharedPreferenceChangeListener(onSettingsChangeListener)
            onSettingsChangeListener = null
        }

        super.onDestroy()
    }

    override fun onDestroyView() {
        // Ensure that all animations are canceled
        tryGetNewItemsLoadedButton()?.clearAnimation()

        KmsReelsHeaderAdapter.disposeQuietly(kmsReelsTask)
        KmsReelsHeaderAdapter.disposeQuietly(kmsSuggestionsTask)
        kmsLine?.cancel()
        kmsWaiting = false
        kmsWaitingSince = null
        feedBinding.kmsSkeleton.root.clearAnimation()
        feedBinding.itemsList.adapter = null
        _feedBinding = null
        super.onDestroyView()
    }

    // //////////////////////////////////////////////////////////////////////////
    // Handling
    // //////////////////////////////////////////////////////////////////////////

    // KMS : les vidéos déjà connues restent à l'écran pendant qu'on cherche les nouvelles. Avant, elles
    // disparaissaient derrière un compteur (« 23/27 »), à chaque ouverture de l'appli.
    override fun showLoading() {
        super.showLoading()
        isRefreshing = true
        feedBinding.itemsList.animate(true, 0)
        feedBinding.refreshRootView.animate(true, 0)
        feedBinding.swipeRefreshLayout.isRefreshing = false
        kmsShowSkeleton()
    }

    override fun hideLoading() {
        super.hideLoading()
        isRefreshing = false
        kmsMoveLine(0)
        feedBinding.itemsList.animate(true, 0)
        feedBinding.refreshRootView.animate(true, 200)
        feedBinding.swipeRefreshLayout.isRefreshing = false
        kmsShowSkeleton()
    }

    /** KMS : au tout premier chargement, la place des vidéos en gris plutôt qu'un écran vide */
    private fun kmsShowSkeleton() {
        val skeleton = feedBinding.kmsSkeleton.root
        val show = isRefreshing && kmsHasNothing()
        if (skeleton.isVisible == show) return
        skeleton.isVisible = show
        if (show) {
            feedBinding.itemsList.isVisible = false
            skeleton.startAnimation(
                AlphaAnimation(1f, 0.45f).apply {
                    duration = 900
                    repeatMode = Animation.REVERSE
                    repeatCount = Animation.INFINITE
                }
            )
        } else {
            skeleton.clearAnimation()
            feedBinding.itemsList.isVisible = true
        }
    }

    /** KMS : avance la ligne sous le menu, sur 1000 */
    private fun kmsMoveLine(progress: Int) {
        kmsLine?.cancel()
        kmsLine = null
        val line = feedBinding.loadingProgressBar
        if (progress <= line.progress) {
            line.progress = progress
        } else {
            kmsLine = ObjectAnimator.ofInt(line, "progress", line.progress, progress).apply {
                duration = 600
                interpolator = DecelerateInterpolator()
                start()
            }
        }
    }

    override fun showEmptyState() {
        super.showEmptyState()
        isRefreshing = false
        kmsMoveLine(0)
        kmsShowSkeleton()
        feedBinding.itemsList.animateHideRecyclerViewAllowingScrolling()
        feedBinding.refreshRootView.animate(true, 200)
        feedBinding.swipeRefreshLayout.isRefreshing = false
    }

    override fun handleResult(result: FeedState) {
        when (result) {
            is FeedState.ProgressState -> handleProgressState(result)
            is FeedState.LoadedState -> handleLoadedState(result)
            is FeedState.ErrorState -> if (handleErrorState(result)) return
        }

        updateRefreshViewState()
    }

    override fun handleError() {
        super.handleError()
        isRefreshing = false
        kmsMoveLine(0)
        kmsShowSkeleton()
        feedBinding.itemsList.animateHideRecyclerViewAllowingScrolling()
        feedBinding.refreshRootView.animate(false, 0)
        feedBinding.swipeRefreshLayout.isRefreshing = false
    }

    private fun handleProgressState(progressState: FeedState.ProgressState) {
        // KMS : l'écran vient d'être ouvert (ou recréé) pendant une mise à jour
        val known = kmsLastState ?: progressState.loaded
        if (known != null && (!kmsFilled || kmsShowNow)) {
            if (oldestSubscriptionUpdate == null) oldestSubscriptionUpdate = known.oldestUpdate
            kmsShowLoaded(known, null)
        }
        showLoading()

        // de 6 % à 94 % : le début et la fin n'ont pas de mesure
        val max = progressState.maxProgress
        kmsMoveLine(
            when {
                max > 0 -> 60 + 880 * progressState.currentProgress.coerceIn(0, max) / max
                progressState.progressMessage == R.string.feed_processing_message -> 970
                else -> maxOf(60, feedBinding.loadingProgressBar.progress)
            }
        )
    }

    private fun showInfoItemDialog(item: StreamInfoItem) {
        val context = context
        val activity: Activity? = getActivity()
        if (context == null || context.resources == null || activity == null) return

        InfoItemDialog.Builder(activity, context, this, item).create().show()
    }

    private val listenerStreamItem = object : OnItemClickListener, OnItemLongClickListener {
        override fun onItemClick(item: Item<*>, view: View) {
            if (item is StreamItem) {
                val stream = item.streamWithState.stream
                NavigationHelper.openVideoDetailFragment(
                    requireContext(),
                    fm,
                    stream.serviceId,
                    stream.url,
                    stream.title,
                    null,
                    false
                )
            }
        }

        override fun onItemLongClick(item: Item<*>, view: View): Boolean {
            if (item is StreamItem) {
                showInfoItemDialog(item.streamWithState.stream.toStreamInfoItem())
                return true
            }
            return false
        }
    }

    @SuppressLint("StringFormatMatches")
    private fun handleLoadedState(loadedState: FeedState.LoadedState) {
        kmsShowLoaded(loadedState, oldestSubscriptionUpdate)

        val feedsNotLoaded = loadedState.notLoadedCount > 0
        feedBinding.refreshSubtitleText.isVisible = feedsNotLoaded
        if (feedsNotLoaded) {
            feedBinding.refreshSubtitleText.text = getString(
                R.string.feed_subscription_not_loaded_count,
                loadedState.notLoadedCount
            )
        }

        if (oldestSubscriptionUpdate != loadedState.oldestUpdate ||
            (oldestSubscriptionUpdate == null && loadedState.oldestUpdate == null)
        ) {
            // ignore errors if they have already been handled for the current update
            handleItemsErrors(loadedState.itemsErrors)
        }
        oldestSubscriptionUpdate = loadedState.oldestUpdate

        // KMS : à l'ouverture, si les vidéos datent de plus de 30 minutes, on va chercher les nouvelles
        if (!kmsAutoRefreshDone && !isRefreshing) {
            kmsAutoRefreshDone = true
            val lastUpdate = loadedState.oldestUpdate
            if (lastUpdate == null || lastUpdate.isBefore(OffsetDateTime.now().minusMinutes(30))) {
                reloadContent()
                showLoading()
                return
            }
        }

        if (kmsHasNothing()) {
            showEmptyState()
        } else {
            hideLoading()
        }
    }

    /** KMS : montre ces vidéos, et cherche les Reels et les suggestions qui vont avec */
    private fun kmsShowLoaded(loaded: FeedState.LoadedState, since: OffsetDateTime?) {
        val itemVersion = kmsItemVersion()
        loaded.items.forEach { it.itemVersion = itemVersion }
        kmsLastState = loaded
        kmsFilled = true
        kmsReels.visible = kmsChip == 0 || kmsChip == 1
        kmsReels.gridMode = kmsChip == 1
        kmsLoadReels(loaded.items, false)
        kmsLoadSuggestions(false)
        kmsShowList(since)
        listState?.run {
            feedBinding.itemsList.layoutManager?.onRestoreInstanceState(listState)
            listState = null
        }
    }

    private fun handleErrorState(errorState: FeedState.ErrorState): Boolean {
        return if (errorState.error == null) {
            hideLoading()
            false
        } else if (!kmsHasNothing()) { // KMS : on garde les vidéos déjà là
            hideLoading()
            ErrorUtil.showSnackbar(this, ErrorInfo(errorState.error, UserAction.REQUESTED_FEED, "Loading feed"))
            false
        } else {
            showError(ErrorInfo(errorState.error, UserAction.REQUESTED_FEED, "Loading feed"))
            true
        }
    }

    private fun handleItemsErrors(errors: List<Throwable>) {
        errors.forEachIndexed { i, t ->
            if (t is FeedLoadService.RequestException &&
                t.cause is ContentNotAvailableException
            ) {
                disposables.add(
                    Single.fromCallable {
                        NewPipeDatabase.getInstance(requireContext()).subscriptionDAO()
                            .getSubscription(t.subscriptionId)
                    }
                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(
                            { subscriptionEntity ->
                                handleFeedNotAvailable(
                                    subscriptionEntity,
                                    t.cause,
                                    errors.subList(i + 1, errors.size)
                                )
                            },
                            { throwable -> Log.e(TAG, "Unable to process", throwable) }
                        )
                )
                // this will be called on the remaining errors by handleFeedNotAvailable()
                return@handleItemsErrors
            }
        }

        if (errors.isNotEmpty()) {
            // if no error was a ContentNotAvailableException, show a general error snackbar
            ErrorUtil.showSnackbar(this, ErrorInfo(errors, UserAction.REQUESTED_FEED, ""))
        }
    }

    private fun handleFeedNotAvailable(
        subscriptionEntity: SubscriptionEntity,
        cause: Throwable?,
        nextItemsErrors: List<Throwable>
    ) {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val isFastFeedModeEnabled = sharedPreferences.getBoolean(
            getString(R.string.feed_use_dedicated_fetch_method_key),
            false
        )

        val builder = AlertDialog.Builder(requireContext())
            .setTitle(R.string.feed_load_error)
            .setPositiveButton(R.string.unsubscribe) { _, _ ->
                SubscriptionManager(requireContext())
                    .deleteSubscription(subscriptionEntity.serviceId, subscriptionEntity.url!!)
                    .subscribe()
                handleItemsErrors(nextItemsErrors)
            }
            .setNegativeButton(R.string.cancel, null)

        var message = getString(R.string.feed_load_error_account_info, subscriptionEntity.name)
        if (cause is AccountTerminatedException) {
            message += "\n" + getString(R.string.feed_load_error_terminated)
        } else if (cause is ContentNotAvailableException) {
            if (isFastFeedModeEnabled) {
                message += "\n" + getString(R.string.feed_load_error_fast_unknown)
                builder.setNeutralButton(R.string.feed_use_dedicated_fetch_method_disable_button) { _, _ ->
                    sharedPreferences.edit {
                        putBoolean(getString(R.string.feed_use_dedicated_fetch_method_key), false)
                    }
                }
            } else if (!isNullOrEmpty(cause.message)) {
                message += "\n" + cause.message
            }
        }
        builder.setMessage(message)
            .show()
    }

    private fun updateRelativeTimeViews() {
        updateRefreshViewState()
        groupAdapter.notifyItemRangeChanged(
            0,
            groupAdapter.itemCount,
            StreamItem.UPDATE_RELATIVE_TIME
        )
    }

    private fun updateRefreshViewState() {
        feedBinding.refreshText.text = if (isRefreshing) {
            getString(R.string.kms_feed_updating)
        } else {
            getString(
                R.string.feed_oldest_subscription_update,
                oldestSubscriptionUpdate?.let { Localization.relativeTime(it) } ?: "—"
            )
        }
    }

    /**
     * Highlights all items that are after the specified time
     */
    private fun highlightNewItemsAfter(updateTime: OffsetDateTime) {
        var highlightCount = 0

        var doCheck = true

        for (i in 0 until groupAdapter.itemCount) {
            val item = groupAdapter.getItem(i) as StreamItem

            var typeface = Typeface.DEFAULT
            var backgroundSupplier = { ctx: Context ->
                resolveDrawable(ctx, android.R.attr.selectableItemBackground)
            }
            if (doCheck && !item.suggested) { // KMS : une suggestion n'est pas une nouveauté
                // If the uploadDate is null or true we should highlight the item
                if (item.streamWithState.stream.uploadDate?.isAfter(updateTime) != false) {
                    highlightCount++

                    typeface = Typeface.DEFAULT_BOLD
                    backgroundSupplier = { ctx: Context ->
                        // Merge the drawables together. Otherwise we would lose the "select" effect
                        LayerDrawable(
                            arrayOf(
                                resolveDrawable(ctx, R.attr.dashed_border),
                                resolveDrawable(ctx, android.R.attr.selectableItemBackground)
                            )
                        )
                    }
                } else if (kmsChip != 0) { // KMS : « Tous » n'est pas rangé par date
                    // Decreases execution time due to the order of the items (newest always on top)
                    // Once a item is is before the updateTime we can skip all following items
                    doCheck = false
                }
            }

            // The highlighter has to be always set
            // When it's only set on items that are highlighted it will highlight all items
            // due to the fact that itemRoot is getting recycled
            item.execBindEnd = Consumer { viewBinding ->
                val context = viewBinding.itemRoot.context
                viewBinding.itemRoot.background = backgroundSupplier.invoke(context)
                viewBinding.itemVideoTitleView.typeface = typeface
            }
        }

        // Force updates all items so that the highlighting is correct
        // If this isn't done visible items that are already highlighted will stay in a highlighted
        // state until the user scrolls them out of the visible area which causes a update/bind-call
        groupAdapter.notifyItemRangeChanged(
            0,
            highlightCount.coerceIn(lastNewItemsCount, groupAdapter.itemCount)
        )

        if (highlightCount > 0 && feedBinding.itemsList.canScrollVertically(-1)) {
            showNewItemsLoaded()
        }

        lastNewItemsCount = highlightCount
    }

    private fun showNewItemsLoaded() {
        tryGetNewItemsLoadedButton()?.clearAnimation()
        tryGetNewItemsLoadedButton()
            ?.slideUp(
                250L,
                delay = 100,
                translationPercent = 0.04f,
                execOnEnd = {
                    // Disabled animations would result in immediately hiding the button
                    // after it showed up
                    // Context can be null in some cases, so we have to make sure it is not null in
                    // order to avoid a NullPointerException
                    context?.let {
                        // KMS : tant que la nouvelle liste attend, le bouton reste
                        if (!kmsWaiting && DeviceUtils.hasAnimationsAnimatorDurationEnabled(it)) {
                            // Hide the new items button after 10s
                            hideNewItemsLoaded(true, 10000)
                        }
                    }
                }
            )
    }

    private fun hideNewItemsLoaded(animate: Boolean, delay: Long = 0) {
        tryGetNewItemsLoadedButton()?.clearAnimation()
        if (animate) {
            tryGetNewItemsLoadedButton()?.animate(
                false,
                200,
                delay = delay,
                execOnEnd = {
                    // Make the layout invisible so that the onScroll toTop method
                    // only does necessary work
                    tryGetNewItemsLoadedButton()?.isVisible = false
                }
            )
        } else {
            tryGetNewItemsLoadedButton()?.isVisible = false
        }
    }

    /**
     * The view/button can be disposed/set to null under certain circumstances.
     * E.g. when the animation is still in progress but the view got destroyed.
     * This method is a helper for such states and can be used in affected code blocks.
     */
    private fun tryGetNewItemsLoadedButton(): Button? {
        return _feedBinding?.newItemsLoadedButton
    }

    // /////////////////////////////////////////////////////////////////////////
    // Load Service Handling
    // /////////////////////////////////////////////////////////////////////////

    override fun doInitialLoadLogic() {}

    override fun reloadContent() {
        hideNewItemsLoaded(false)
        kmsLastState?.let {
            kmsLoadReels(it.items, true)
            kmsLoadSuggestions(true)
        }

        getActivity()?.startService(
            Intent(requireContext(), FeedLoadService::class.java).apply {
                putExtra(FeedLoadService.EXTRA_GROUP_ID, groupId)
            }
        )
        listState = null
    }

    companion object {
        // KMS : boutons du menu horizontal qui filtrent le fil, et ceux qui lancent une recherche
        private val KMS_FILTERS = mapOf(
            KmsMenu.ALL to 0,
            KmsMenu.REELS to 1,
            KmsMenu.VIDEOS to 2,
            KmsMenu.LIVE to 3,
            KmsMenu.UNWATCHED to 4
        )
        private val KMS_QUERIES = mapOf(
            KmsMenu.MUSIC to R.string.kms_query_music,
            KmsMenu.GAMING to R.string.kms_query_gaming,
            KmsMenu.NEWS to R.string.kms_query_news,
            KmsMenu.SPORT to R.string.kms_query_sport,
            KmsMenu.COOKING to R.string.kms_query_cooking
        )
        const val KEY_GROUP_ID = "ARG_GROUP_ID"
        const val KEY_GROUP_NAME = "ARG_GROUP_NAME"

        @JvmStatic
        fun newInstance(groupId: Long = FeedGroupEntity.GROUP_ALL_ID, groupName: String? = null): FeedFragment {
            val feedFragment = FeedFragment()
            feedFragment.arguments = bundleOf(KEY_GROUP_ID to groupId, KEY_GROUP_NAME to groupName)
            return feedFragment
        }
    }
}
