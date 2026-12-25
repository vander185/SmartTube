package org.schabi.newpipe.fragments;

import static android.widget.RelativeLayout.ABOVE;
import static android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM;
import static android.widget.RelativeLayout.ALIGN_PARENT_TOP;
import static android.widget.RelativeLayout.BELOW;
import static com.google.android.material.tabs.TabLayout.INDICATOR_GRAVITY_BOTTOM;
import static com.google.android.material.tabs.TabLayout.INDICATOR_GRAVITY_TOP;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.RelativeLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentStatePagerAdapterMenuWorkaround;
import androidx.preference.PreferenceManager;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;

import org.schabi.newpipe.BaseFragment;
import org.schabi.newpipe.R;
import org.schabi.newpipe.databinding.FragmentMainBinding;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.local.feed.KmsMenuEditor;
import org.schabi.newpipe.local.playlist.LocalPlaylistFragment;
import org.schabi.newpipe.settings.tabs.Tab;
import org.schabi.newpipe.settings.tabs.TabsManager;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.ServiceHelper;
import org.schabi.newpipe.util.ThemeHelper;
import org.schabi.newpipe.views.KmsDragSort;
import org.schabi.newpipe.views.ScrollableTabLayout;

import java.util.ArrayList;
import java.util.List;

public class MainFragment extends BaseFragment implements TabLayout.OnTabSelectedListener {
    private FragmentMainBinding binding;
    private SelectedTabsPagerAdapter pagerAdapter;

    private final List<Tab> tabsList = new ArrayList<>();
    private TabsManager tabsManager;

    private boolean hasTabsChanged = false;
    private boolean kmsSavingTabs = false;

    private SharedPreferences prefs;
    private boolean youtubeRestrictedModeEnabled;
    private String youtubeRestrictedModeEnabledKey;
    private boolean mainTabsPositionBottom;
    private String mainTabsPositionKey;
    private int kmsNormalInset = -1; // KMS : marge de la barre du haut hors de l'accueil

    /*//////////////////////////////////////////////////////////////////////////
    // Fragment's LifeCycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
        tabsManager = TabsManager.getManager(activity);
        tabsManager.setSavedTabsListener(() -> {
            if (DEBUG) {
                Log.d(TAG, "TabsManager.SavedTabsChangeListener: "
                        + "onTabsChanged called, isResumed = " + isResumed());
            }
            if (isResumed() && !kmsSavingTabs) {
                setupTabs();
            } else {
                hasTabsChanged = true;
            }
        });

        prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        youtubeRestrictedModeEnabledKey = getString(R.string.youtube_restricted_mode_enabled);
        youtubeRestrictedModeEnabled = prefs.getBoolean(youtubeRestrictedModeEnabledKey, false);
        mainTabsPositionKey = getString(R.string.main_tabs_position_key);
        mainTabsPositionBottom = prefs.getBoolean(mainTabsPositionKey, true);
    }

    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_main, container, false);
    }

    @Override
    protected void initViews(final View rootView, final Bundle savedInstanceState) {
        super.initViews(rootView, savedInstanceState);

        binding = FragmentMainBinding.bind(rootView);

        binding.mainTabLayout.setupWithViewPager(binding.pager);
        binding.mainTabLayout.addOnTabSelectedListener(this);

        setupTabs();
        updateTabLayoutPosition();
    }

    @Override
    public void onResume() {
        super.onResume();

        final boolean newYoutubeRestrictedModeEnabled =
                prefs.getBoolean(youtubeRestrictedModeEnabledKey, false);
        if (youtubeRestrictedModeEnabled != newYoutubeRestrictedModeEnabled || hasTabsChanged) {
            youtubeRestrictedModeEnabled = newYoutubeRestrictedModeEnabled;
            setupTabs();
        }

        if (binding != null && !tabsList.isEmpty()) {
            updateTitleForTab(binding.pager.getCurrentItem());
        }

        final boolean newMainTabsPosition = prefs.getBoolean(mainTabsPositionKey, true);
        if (mainTabsPositionBottom != newMainTabsPosition) {
            mainTabsPositionBottom = newMainTabsPosition;
            updateTabLayoutPosition();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        tabsManager.unsetSavedTabsListener();
        if (binding != null) {
            binding.pager.setAdapter(null);
            binding = null;
        }
    }

    @Override
    public void onDestroyView() {
        kmsSetToolbarInset(false);
        super.onDestroyView();
        binding = null;
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Menu
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public void onCreateOptionsMenu(@NonNull final Menu menu,
                                    @NonNull final MenuInflater inflater) {
        super.onCreateOptionsMenu(menu, inflater);
        if (DEBUG) {
            Log.d(TAG, "onCreateOptionsMenu() called with: "
                    + "menu = [" + menu + "], inflater = [" + inflater + "]");
        }
        inflater.inflate(R.menu.menu_main_fragment, menu);
        kmsSetupSearchBar(menu.findItem(R.id.action_search));

        final ActionBar supportActionBar = activity.getSupportActionBar();
        if (supportActionBar != null) {
            supportActionBar.setDisplayHomeAsUpEnabled(false);
        }
    }

    /** KMS : la loupe devient le logo suivi d'une barre de recherche, entre le menu et les boutons */
    private void kmsSetupSearchBar(@Nullable final MenuItem item) {
        final View bar = item != null ? item.getActionView() : null;
        if (bar == null) {
            return;
        }
        bar.findViewById(R.id.kms_search_pill)
                .setOnClickListener(v -> onOptionsItemSelected(item));
        // largeur approchée (menu, œil, 3 points), puis exacte dès que la barre est affichée
        kmsSetWidth(bar, (int) ((getResources().getConfiguration().screenWidthDp - 56 - 48 - 40)
                * getResources().getDisplayMetrics().density));
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.post(() -> kmsFillToolbar(v)));
        kmsSetToolbarInset(true);
    }

    private static void kmsSetWidth(final View bar, final int width) {
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        if (lp == null) {
            lp = new ViewGroup.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        lp.width = width;
        bar.setLayoutParams(lp);
    }

    /** KMS : donne au logo et à la recherche toute la place libre, sans vide à gauche */
    private static void kmsFillToolbar(final View bar) {
        if (!(bar.getParent() instanceof ViewGroup)
                || !(bar.getParent().getParent() instanceof Toolbar)) {
            return;
        }
        final ViewGroup menuView = (ViewGroup) bar.getParent();
        final Toolbar toolbar = (Toolbar) menuView.getParent();
        int free = toolbar.getWidth() - toolbar.getPaddingLeft() - toolbar.getPaddingRight()
                - menuView.getPaddingLeft() - menuView.getPaddingRight();
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            final View child = toolbar.getChildAt(i);
            if (child instanceof ImageButton && child.getVisibility() == View.VISIBLE) {
                free -= child.getWidth(); // bouton menu
            }
        }
        boolean alone = true;
        for (int i = 0; i < menuView.getChildCount(); i++) {
            final View child = menuView.getChildAt(i);
            if (child != bar && child.getVisibility() == View.VISIBLE) {
                free -= child.getWidth();
                alone = false;
            }
        }
        final float density = bar.getResources().getDisplayMetrics().density;
        // aucun bouton à droite : petite marge pour ne pas toucher le bord de l'écran
        final int end = alone ? (int) (12 * density) : 0;
        if (bar.getPaddingEnd() != end) {
            bar.setPaddingRelative(0, 0, end, 0);
        }
        final int min = (int) (140 * density);
        if (toolbar.getWidth() > 0 && Math.max(min, free) != bar.getLayoutParams().width) {
            kmsSetWidth(bar, Math.max(min, free));
        }
    }

    /** KMS : sur l'accueil, pas de marge entre le bouton menu et le logo ; ailleurs, la marge normale */
    private void kmsSetToolbarInset(final boolean home) {
        final Toolbar toolbar = activity != null ? activity.findViewById(R.id.toolbar) : null;
        if (toolbar == null) {
            return;
        }
        if (home && kmsNormalInset < 0) {
            kmsNormalInset = toolbar.getContentInsetStartWithNavigation();
            toolbar.setContentInsetStartWithNavigation(0);
        } else if (!home && kmsNormalInset >= 0) {
            toolbar.setContentInsetStartWithNavigation(kmsNormalInset);
            kmsNormalInset = -1;
        }
    }

    @Override
    public boolean onOptionsItemSelected(final MenuItem item) {
        if (item.getItemId() == R.id.action_search) {
            try {
                NavigationHelper.openSearchFragment(getFM(),
                        ServiceHelper.getSelectedServiceId(activity), "");
            } catch (final Exception e) {
                ErrorUtil.showUiErrorSnackbar(this, "Opening search fragment", e);
            }
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Tabs
    //////////////////////////////////////////////////////////////////////////*/

    private void setupTabs() {
        tabsList.clear();
        tabsList.addAll(tabsManager.getTabs());

        if (pagerAdapter == null || !pagerAdapter.sameTabs(tabsList)) {
            pagerAdapter = new SelectedTabsPagerAdapter(requireContext(),
                    getChildFragmentManager(), tabsList);
        }

        binding.pager.setAdapter(null);
        binding.pager.setAdapter(pagerAdapter);

        updateTabsIconAndDescription();
        updateTitleForTab(binding.pager.getCurrentItem());

        hasTabsChanged = false;
    }

    private void updateTabsIconAndDescription() {
        for (int i = 0; i < tabsList.size(); i++) {
            final TabLayout.Tab tabToSet = binding.mainTabLayout.getTabAt(i);
            if (tabToSet != null) {
                final Tab tab = tabsList.get(i);
                tabToSet.setIcon(tab.getTabIconRes(requireContext()));
                tabToSet.setContentDescription(tab.getTabName(requireContext()));
                // KMS : libellé sous l'icône, comme la barre du bas de YouTube
                tabToSet.setText(kmsShortTabName(tab.getTabName(requireContext())));
            }
        }
        kmsSetupTabDrag();
    }

    /**
     * KMS : ranger les onglets avec le doigt. Appui long sur un onglet, puis on le glisse où on veut ;
     * relâché sur place, il propose de l'enlever ou de choisir les onglets.
     */
    private void kmsSetupTabDrag() {
        final View row = binding.mainTabLayout.getChildAt(0);
        if (!(row instanceof ViewGroup)) {
            return;
        }
        new KmsDragSort(binding.mainTabLayout, (ViewGroup) row, new KmsDragSort.Listener() {
            @Override
            public boolean canMove(final int index) {
                return index < tabsList.size();
            }

            @Override
            public void onMoved(final int from, final int to) {
                kmsMoveTab(from, to);
            }

            @Override
            public void onHold(final int index, @NonNull final View view) {
                kmsShowTabOptions(index, view);
            }
        }).attach();
    }

    private void kmsMoveTab(final int from, final int to) {
        if (binding == null || from >= tabsList.size() || to >= tabsList.size()) {
            return;
        }
        final List<Tab> tabs = new ArrayList<>(tabsList);
        final Tab open = tabs.get(binding.pager.getCurrentItem());
        tabs.add(to, tabs.remove(from));
        kmsSaveTabs(tabs, open);
    }

    /**
     * Enregistre les onglets, puis refait la barre en restant sur l'onglet ouvert. Pas pendant
     * l'enregistrement : les pages remplacées sont prévenues du changement elles aussi, et ne
     * doivent pas avoir disparu entre-temps (l'appli s'arrêtait).
     */
    private void kmsSaveTabs(final List<Tab> tabs, final Tab open) {
        kmsSavingTabs = true;
        tabsManager.saveTabs(tabs);
        kmsSavingTabs = false;
        if (binding == null) {
            return; // refaite au prochain affichage, voir onResume()
        }
        setupTabs();
        final int position = tabs.indexOf(open);
        if (position >= 0) {
            binding.pager.setCurrentItem(position, false);
        }
    }

    private void kmsShowTabOptions(final int index, final View anchor) {
        if (index >= tabsList.size()) {
            return;
        }
        final PopupMenu popup = new PopupMenu(requireContext(), anchor);
        final Menu menu = popup.getMenu();
        if (KmsMenuEditor.needsMoveButtons(anchor)) {
            if (index > 0) {
                menu.add(0, 1, 0, R.string.kms_move_before);
            }
            if (index < tabsList.size() - 1) {
                menu.add(0, 2, 1, R.string.kms_move_after);
            }
        }
        if (tabsList.size() > 1) {
            menu.add(0, 3, 2, R.string.kms_tab_remove);
        }
        menu.add(0, 4, 3, R.string.kms_tab_choose);
        popup.setOnMenuItemClickListener(item -> {
            if (binding == null) {
                return true;
            }
            switch (item.getItemId()) {
                case 1:
                    kmsMoveTab(index, index - 1);
                    break;
                case 2:
                    kmsMoveTab(index, index + 1);
                    break;
                case 3:
                    final List<Tab> tabs = new ArrayList<>(tabsList);
                    final Tab open = tabs.get(binding.pager.getCurrentItem());
                    tabs.remove(index);
                    kmsSaveTabs(tabs, open);
                    break;
                default:
                    KmsMenuEditor.openCustomize(requireContext());
                    break;
            }
            return true;
        });
        popup.show();
    }

    private void updateTitleForTab(final int tabPosition) {
        // KMS : pas de titre sur l'accueil : le logo est à sa place, l'onglet ouvert se lit en bas
        setTitle("");
    }

    /** KMS : libellé court sous l'icône d'un onglet du bas (noms choisis un par un, sinon le nom entier) */
    private static String kmsShortTabName(final String name) {
        if (name == null) {
            return null;
        }
        switch (name) {
            case "Playlists enregistrées":
            case "Bookmarked Playlists":
                return "Playlists";
            case "Vidéos les plus vues":
            case "Most Played":
                return "Top";
            case "Dernière lecture":
            case "Last Played":
                return "Récents";
            case "Téléchargements":
            case "Downloads":
                return "Téléchargés";
            default:
                break;
        }
        if (name.length() <= 12) {
            return name;
        }
        return name.substring(0, 11).trim() + "…";
    }

    public void commitPlaylistTabs() {
        pagerAdapter.getLocalPlaylistFragments()
                .stream()
                .forEach(LocalPlaylistFragment::saveImmediate);
    }

    private void updateTabLayoutPosition() {
        final ScrollableTabLayout tabLayout = binding.mainTabLayout;
        final ViewPager viewPager = binding.pager;
        final boolean bottom = mainTabsPositionBottom;

        // change layout params to make the tab layout appear either at the top or at the bottom
        final var tabParams = (RelativeLayout.LayoutParams) tabLayout.getLayoutParams();
        final var pagerParams = (RelativeLayout.LayoutParams) viewPager.getLayoutParams();

        tabParams.removeRule(bottom ? ALIGN_PARENT_TOP : ALIGN_PARENT_BOTTOM);
        tabParams.addRule(bottom ? ALIGN_PARENT_BOTTOM : ALIGN_PARENT_TOP);
        pagerParams.removeRule(bottom ? BELOW : ABOVE);
        pagerParams.addRule(bottom ? ABOVE : BELOW, R.id.main_tab_layout);
        tabLayout.setSelectedTabIndicatorGravity(
                bottom ? INDICATOR_GRAVITY_TOP : INDICATOR_GRAVITY_BOTTOM);

        tabLayout.setLayoutParams(tabParams);
        viewPager.setLayoutParams(pagerParams);

        // change the background and icon color of the tab layout:
        // service-colored at the top, app-background-colored at the bottom
        tabLayout.setBackgroundColor(ThemeHelper.resolveColorFromAttr(requireContext(),
                bottom ? android.R.attr.windowBackground : R.attr.colorPrimary));

        @ColorInt final int iconColor = bottom
                ? ThemeHelper.resolveColorFromAttr(requireContext(), android.R.attr.colorAccent)
                : Color.WHITE;
        tabLayout.setTabRippleColor(ColorStateList.valueOf(iconColor).withAlpha(32));
        tabLayout.setTabIconTint(ColorStateList.valueOf(iconColor));
        tabLayout.setSelectedTabIndicatorColor(iconColor);

        if (bottom) {
            // KMS : barre du bas comme YouTube : onglet ouvert en turquoise KMS, les autres en gris, sans trait
            final ColorStateList kmsTint = new ColorStateList(
                    new int[][]{{android.R.attr.state_selected}, {}},
                    new int[]{ThemeHelper.resolveColorFromAttr(requireContext(), R.attr.kmsAccent),
                            0xFFAAAAAA});
            tabLayout.setTabIconTint(kmsTint);
            tabLayout.setTabTextColors(kmsTint);
            tabLayout.setTabRippleColor(ColorStateList.valueOf(Color.WHITE).withAlpha(32));
            tabLayout.setSelectedTabIndicatorHeight(0);
        } else {
            tabLayout.setTabTextColors(ColorStateList.valueOf(Color.WHITE));
            tabLayout.setSelectedTabIndicatorHeight(
                    (int) (2 * getResources().getDisplayMetrics().density));
        }
    }

    @Override
    public void onTabSelected(final TabLayout.Tab selectedTab) {
        if (DEBUG) {
            Log.d(TAG, "onTabSelected() called with: selectedTab = [" + selectedTab + "]");
        }
        updateTitleForTab(selectedTab.getPosition());
    }

    @Override
    public void onTabUnselected(final TabLayout.Tab tab) { }

    @Override
    public void onTabReselected(final TabLayout.Tab tab) {
        if (DEBUG) {
            Log.d(TAG, "onTabReselected() called with: tab = [" + tab + "]");
        }
        updateTitleForTab(tab.getPosition());
    }

    public static final class SelectedTabsPagerAdapter
            extends FragmentStatePagerAdapterMenuWorkaround {
        private final Context context;
        private final List<Tab> internalTabsList;
        /**
         * Keep reference to LocalPlaylistFragments, because their data can be modified by the user
         * during runtime and changes are not committed immediately. However, in some cases,
         * the changes need to be committed immediately by calling
         * {@link LocalPlaylistFragment#saveImmediate()}.
         * The fragments are removed when {@link LocalPlaylistFragment#onDestroy()} is called.
         */
        private final List<LocalPlaylistFragment> localPlaylistFragments = new ArrayList<>();

        private SelectedTabsPagerAdapter(final Context context,
                                         final FragmentManager fragmentManager,
                                         final List<Tab> tabsList) {
            super(fragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT);
            this.context = context;
            this.internalTabsList = new ArrayList<>(tabsList);
        }

        @NonNull
        @Override
        public Fragment getItem(final int position) {
            final Tab tab = internalTabsList.get(position);

            final Fragment fragment;
            try {
                fragment = tab.getFragment(context);
            } catch (final Throwable t) {
                return new BlankFragment(new ErrorInfo(t, UserAction.GETTING_MAIN_SCREEN_TAB,
                        "Tab " + tab.getClass().getSimpleName() + ":" + tab.getTabName(context)));
            }

            if (fragment instanceof BaseFragment) {
                ((BaseFragment) fragment).useAsFrontPage(true);
            }

            if (fragment instanceof LocalPlaylistFragment) {
                localPlaylistFragments.add((LocalPlaylistFragment) fragment);
            }

            return fragment;
        }

        public List<LocalPlaylistFragment> getLocalPlaylistFragments() {
            return localPlaylistFragments;
        }

        @Override
        public int getItemPosition(@NonNull final Object object) {
            // Causes adapter to reload all Fragments when
            // notifyDataSetChanged is called
            return POSITION_NONE;
        }

        @Override
        public int getCount() {
            return internalTabsList.size();
        }

        public boolean sameTabs(final List<Tab> tabsToCompare) {
            return internalTabsList.equals(tabsToCompare);
        }
    }
}
