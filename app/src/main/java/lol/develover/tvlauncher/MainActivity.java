package lol.develover.tvlauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity implements GridAdapter.Listener {

    private static final long TINT_DELAY_MS = 120;
    private static final long CROSSFADE_MS = 450;
    private static final long HERO_FADE_MS = 200;
    private static final long MINUTE_MS = 60_000L;
    /** Width of the info panel in the sidebar layout, and the dock top in the grid layouts. */
    private static final int SIDEBAR_WIDTH_DP = 300;
    private static final int GRID_DOCK_TOP_DP = 150;
    private static final int SIDEBAR_DOCK_TOP_DP = 56;
    private static final float BACKDROP_ALPHA = 0.6f;
    private static final float BACKDROP_BLUR_DP = 8;

    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable applyTint = this::crossfadeTint;
    private final Runnable idleTimeout = this::onIdle;
    /** Created only on Android 13+, where Back goes through OnBackInvokedDispatcher. */
    @Nullable
    private OnBackInvokedCallback ignoreBackCallback;

    private final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reload();
        }
    };

    private final BroadcastReceiver timeChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateClocks();
        }
    };

    private LauncherPrefs prefs;
    private ThemeStore themes;
    private Theme theme;
    private ThemePainter painter;
    /** theme.json's last change when this screen was built; a newer push rebuilds it. */
    private long themeStamp;
    private Map<String, AppEntry> allApps = new HashMap<>();
    private int dockCapacity;

    private RecyclerView grid;
    private GridLayoutManager layoutManager;
    private GridAdapter adapter;
    private View header;
    private View hero;
    private TextView heroTitle;
    private View tintFront;
    private View tintBack;
    private View networkPill;
    private ImageView heroBackdrop;
    @Nullable
    private ClockText heroClock;

    private ClockText headerClock;
    private ClockText screensaverClock;
    private NetworkStatus networkStatus;
    private WallpaperController wallpaper;
    private Screensaver screensaver;
    @Nullable
    private GlassMenu openMenu;

    private int dockTop;
    private int dockShift;
    private int gridFocusTop;
    private int dockRowHeight;
    private int gridRowStart;
    private int cardMarginV;
    private int scrollY;
    private boolean resumed;
    /** Set when a key woke the screensaver, so its key-up does not also act on the home screen. */
    private boolean swallowKeyUp;

    /** Glow colour wanted after the tint delay; null fades the glow out. */
    @Nullable
    private Integer pendingTint;
    @Nullable
    private Integer shownTint;
    private int lastAccent;
    @Nullable
    private AppEntry shownHero;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        themes = new ThemeStore(this);
        String requested = getIntent().getStringExtra(ThemeStore.EXTRA_THEME);
        if (requested != null) {
            themes.activate(requested);
        }
        theme = themes.active();
        themeStamp = themes.activeStamp();
        painter = new ThemePainter(this, theme);
        Motion.configure(theme.motion);
        setContentView(R.layout.activity_main);

        Resources res = getResources();
        prefs = new LauncherPrefs(this);
        dockCapacity = Math.min(res.getInteger(R.integer.dock_capacity), theme.columns);
        lastAccent = getColor(R.color.tile_default);

        header = findViewById(R.id.header);
        hero = findViewById(R.id.hero);
        heroTitle = findViewById(R.id.hero_title);
        tintFront = findViewById(R.id.tint_a);
        tintBack = findViewById(R.id.tint_b);
        grid = findViewById(R.id.grid);
        heroBackdrop = findViewById(R.id.hero_backdrop);

        setUpGrid(res);
        setUpPills();
        applyTheme();

        headerClock = new ClockText(this, findViewById(R.id.clock_time), findViewById(R.id.clock_suffix),
                findViewById(R.id.date), findViewById(R.id.greeting));
        screensaverClock = new ClockText(this, findViewById(R.id.screensaver_time),
                findViewById(R.id.screensaver_suffix), findViewById(R.id.screensaver_date), null);
        if (theme.layout == Theme.Layout.MINIMAL) {
            heroClock = new ClockText(this, findViewById(R.id.hero_clock_time), findViewById(R.id.hero_clock_suffix),
                    findViewById(R.id.hero_clock_date), null);
        }
        updateClocks();

        wallpaper = new WallpaperController(this, findViewById(R.id.wallpaper_a), findViewById(R.id.wallpaper_b),
                findViewById(R.id.wallpaper_veil), loader, mainHandler);
        wallpaper.setVeil(Theme.withAlpha(theme.background, theme.veil));
        File themeFolder = themes.folder(theme.id);
        if (theme.backgroundType == Theme.BackgroundType.IMAGE && themeFolder != null && theme.backgroundImage != null) {
            wallpaper.showImage(new File(themeFolder, theme.backgroundImage), painter.dp(theme.blur));
        }
        screensaver = new Screensaver(this, findViewById(R.id.screensaver), findViewById(R.id.screensaver_glow),
                findViewById(R.id.screensaver_clock), mainHandler);
        networkStatus = new NetworkStatus(this, mainHandler, this::showNetwork);

        IntentFilter packages = new IntentFilter();
        packages.addAction(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
        packages.addDataScheme("package");
        registerReceiver(packagesChanged, packages);

        IntentFilter time = new IntentFilter();
        time.addAction(Intent.ACTION_TIME_TICK);
        time.addAction(Intent.ACTION_TIME_CHANGED);
        time.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeChanged, time);

        ignoreBack();

        reload();
    }

    private void setUpGrid(Resources res) {
        Theme.Layout layout = theme.layout;
        int columns = theme.columns;
        int sidePadding = res.getDimensionPixelSize(R.dimen.grid_side_padding);
        int startPadding = layout == Theme.Layout.SIDEBAR ? dpToPx(SIDEBAR_WIDTH_DP) : sidePadding;
        int marginH = res.getDimensionPixelSize(R.dimen.card_margin_h);
        int marginV = res.getDimensionPixelSize(R.dimen.card_margin_v);
        int screenWidth = res.getDisplayMetrics().widthPixels;
        int screenHeight = res.getDisplayMetrics().heightPixels;
        int cellWidth = (screenWidth - startPadding - sidePadding) / columns;
        int cardHeight = (cellWidth - 2 * marginH) * 9 / 16;

        cardMarginV = marginV;
        switch (layout) {
            case GRID:
                dockTop = dpToPx(GRID_DOCK_TOP_DP);
                dockShift = 0;
                break;
            case SIDEBAR:
                dockTop = dpToPx(SIDEBAR_DOCK_TOP_DP);
                dockShift = 0;
                break;
            default:
                dockTop = res.getDimensionPixelSize(R.dimen.dock_top);
                dockShift = res.getDimensionPixelSize(R.dimen.dock_shift);
                break;
        }
        int dockGap = res.getDimensionPixelSize(R.dimen.dock_gap);
        dockRowHeight = cardHeight + 2 * marginV + dockGap;
        // Card top of the first grid row once the dock has moved up to make room.
        gridFocusTop = dockTop - dockShift + dockRowHeight;
        // Card top of the first grid row while nothing is scrolled.
        gridRowStart = dockTop + dockRowHeight;

        // The big app name ends just above the dock tray.
        hero.getLayoutParams().height = dockTop - res.getDimensionPixelSize(R.dimen.dock_padding)
                - res.getDimensionPixelSize(R.dimen.hero_title_gap);
        hero.requestLayout();

        boolean hasHero = layout == Theme.Layout.CLASSIC || layout == Theme.Layout.ROWS
                || layout == Theme.Layout.MINIMAL;
        hero.setVisibility(hasHero ? View.VISIBLE : View.GONE);
        // Layouts with the big name above the dock do not repeat it under the dock cards.
        boolean dockShowsLabels = layout != Theme.Layout.CLASSIC && layout != Theme.Layout.ROWS;
        adapter = new GridAdapter(this, this, painter, columns, dockCapacity, cardHeight, dockShowsLabels);
        layoutManager = new GridLayoutManager(this, columns) {
            @Override
            public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent, @NonNull View child,
                    @NonNull Rect rect, boolean immediate, boolean focusedChildVisible) {
                // Scrolling follows focus in onEntryFocused, to the dock and grid positions of the design.
                return false;
            }
        };
        layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return adapter.spanSize(position);
            }
        });
        grid.setLayoutManager(layoutManager);
        grid.setAdapter(adapter);
        grid.setItemAnimator(null);
        boolean drawTray = layout == Theme.Layout.CLASSIC || layout == Theme.Layout.MINIMAL;
        grid.addItemDecoration(new DockDecoration(this, adapter, painter, drawTray));
        // Top padding puts the dock cards at dockTop; bottom padding lets the last row reach gridFocusTop.
        grid.setPadding(startPadding, dockTop - marginV, sidePadding, screenHeight);
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                scrollY = computeScrollY();
                hero.setTranslationY(-scrollY);
                // The header stays put while the dock rises, then scrolls away with the grid.
                // The sidebar panel never moves.
                if (theme.layout != Theme.Layout.SIDEBAR) {
                    header.setTranslationY(-Math.max(0, scrollY - dockShift));
                }
            }
        });
    }

    /**
     * Scroll offset worked out from the first laid-out item, since every row of a kind has the same
     * height. Robust to jumps, unlike summing dy, and unlike computeVerticalScrollOffset(), which is
     * only an estimate when rows differ in height.
     */
    private int computeScrollY() {
        View first = layoutManager.getChildCount() > 0 ? layoutManager.getChildAt(0) : null;
        if (first == null) {
            return 0;
        }
        int position = grid.getChildAdapterPosition(first);
        if (position == RecyclerView.NO_POSITION) {
            return scrollY;
        }
        int cardTop = first.getTop();
        if (position < adapter.dockRowSize()) {
            return dockTop - cardTop;
        }
        int row = (position - adapter.dockRowSize()) / layoutManager.getSpanCount();
        int rowHeight = first.getHeight() + 2 * cardMarginV;
        return gridRowStart + row * rowHeight - cardTop;
    }

    private void setUpPills() {
        View inputs = findViewById(R.id.pill_inputs);
        Intent inputsIntent = AppRepository.inputsIntent(this);
        if (inputsIntent == null) {
            inputs.setVisibility(View.GONE);
        } else {
            setPill(inputs, R.drawable.ic_inputs, getString(R.string.inputs));
            inputs.setOnClickListener(v -> launch(inputsIntent, getString(R.string.inputs)));
        }

        networkPill = findViewById(R.id.pill_network);
        networkPill.setOnClickListener(v -> launchFirst(AppRepository.networkIntents()));

        View settings = findViewById(R.id.pill_settings);
        setPill(settings, R.drawable.ic_settings, getString(R.string.settings));
        settings.setOnClickListener(v -> launch(AppRepository.settingsIntent(this), getString(R.string.settings)));
        settings.setOnLongClickListener(v -> {
            showLauncherSettings();
            return true;
        });
    }

    private static void setPill(View pill, int iconRes, CharSequence label) {
        ((ImageView) pill.findViewById(R.id.pill_icon)).setImageResource(iconRes);
        ((TextView) pill.findViewById(R.id.pill_label)).setText(label);
        pill.setContentDescription(label);
    }

    private void showNetwork(NetworkStatus.Kind kind) {
        switch (kind) {
            case ETHERNET:
                setPill(networkPill, R.drawable.ic_ethernet, getString(R.string.network_ethernet));
                break;
            case WIFI:
                setPill(networkPill, R.drawable.ic_wifi, getString(R.string.network_wifi));
                break;
            default:
                setPill(networkPill, R.drawable.ic_wifi_off, getString(R.string.network_none));
                break;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        updateClocks();
        networkStatus.start();
        if (themes.activeStamp() != themeStamp) {
            // The theme was pushed again while away: rebuild with it.
            recreate();
            return;
        }
        if (theme.backgroundType == Theme.BackgroundType.PHOTOS) {
            // Re-reads the folder, so photos pushed while away show up.
            wallpaper.apply(prefs.wallpaperEnabled(), prefs.rotationMinutes());
        }
        resetIdleTimer();
    }

    @Override
    protected void onPause() {
        resumed = false;
        mainHandler.removeCallbacks(idleTimeout);
        networkStatus.stop();
        wallpaper.pause();
        screensaver.hide();
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String requested = intent.getStringExtra(ThemeStore.EXTRA_THEME);
        if (requested != null && !requested.equals(theme.id) && themes.activate(requested)) {
            recreate();
            return;
        }
        // HOME pressed while already home: close what is open and go back to the first tile.
        screensaver.hide();
        if (openMenu != null) {
            openMenu.dismiss();
        }
        grid.scrollBy(0, -scrollY);
        grid.post(this::focusFirst);
    }

    /**
     * The home screen has nowhere to go back to, so Back does nothing. From Android 13 Back goes
     * through OnBackInvokedDispatcher and onBackPressed() is no longer called; older versions get
     * the key swallowed in dispatchKeyEvent instead.
     */
    private void ignoreBack() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ignoreBackCallback = () -> {
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, ignoreBackCallback);
        }
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ignoreBackCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(ignoreBackCallback);
        }
        unregisterReceiver(packagesChanged);
        unregisterReceiver(timeChanged);
        networkStatus.stop();
        mainHandler.removeCallbacksAndMessages(null);
        loader.shutdownNow();
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (screensaver.isShowing()) {
            // Any key just wakes the screen; it does not also move focus or open an app.
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                screensaver.hide();
                swallowKeyUp = true;
                resetIdleTimer();
            }
            return true;
        }
        if (swallowKeyUp && event.getAction() == KeyEvent.ACTION_UP) {
            swallowKeyUp = false;
            return true;
        }
        resetIdleTimer();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void resetIdleTimer() {
        mainHandler.removeCallbacks(idleTimeout);
        int minutes = prefs.screensaverMinutes();
        if (resumed && minutes > 0) {
            mainHandler.postDelayed(idleTimeout, minutes * MINUTE_MS);
        }
    }

    private void onIdle() {
        if (openMenu != null && openMenu.isShowing()) {
            // Keys pressed inside a menu never reach this activity; wait for it to close.
            resetIdleTimer();
            return;
        }
        screensaverClock.update();
        screensaver.show(lastAccent, wallpaper.isShowing());
    }

    private void updateClocks() {
        headerClock.update();
        screensaverClock.update();
        if (heroClock != null) {
            heroClock.update();
        }
    }

    @Override
    public void onEntryFocused(AppEntry entry, int position, boolean inDock) {
        if (inDock) {
            showHero(entry);
            lastAccent = entry.accentColor;
        }
        hero.animate().alpha(inDock ? 1f : 0f).setDuration(Motion.duration(HERO_FADE_MS))
                .setInterpolator(Motion.EASE_OUT).start();

        Integer tint = theme.accent != null ? theme.accent : Integer.valueOf(entry.accentColor);
        pendingTint = inDock && theme.glow ? tint : null;
        mainHandler.removeCallbacks(applyTint);
        mainHandler.postDelayed(applyTint, TINT_DELAY_MS);

        View view = layoutManager.findViewByPosition(position);
        if (view != null) {
            int delta = view.getTop() - (inDock ? dockTop : gridFocusTop);
            if (delta != 0) {
                grid.smoothScrollBy(0, delta);
            }
        }
    }

    @Override
    public void onEntryClicked(AppEntry entry) {
        launch(entry.launchIntent, entry.label);
    }

    @Override
    public void onEntryMenu(AppEntry entry, boolean inDock) {
        GlassMenu menu = new GlassMenu(this, entry.label);
        if (inDock) {
            List<String> dock = adapter.dockKeys();
            int index = dock.indexOf(entry.key);
            menu.action(getString(R.string.menu_remove_from_dock), () -> {
                dock.remove(entry.key);
                saveDock(dock, entry.key);
            });
            if (index > 0) {
                menu.action(getString(R.string.menu_move_left), () -> {
                    Collections.swap(dock, index, index - 1);
                    saveDock(dock, entry.key);
                });
            }
            if (index >= 0 && index < dock.size() - 1) {
                menu.action(getString(R.string.menu_move_right), () -> {
                    Collections.swap(dock, index, index + 1);
                    saveDock(dock, entry.key);
                });
            }
        } else {
            menu.action(getString(R.string.menu_add_to_dock), () -> {
                List<String> dock = adapter.dockKeys();
                if (dock.size() >= dockCapacity) {
                    dock.set(dockCapacity - 1, entry.key);
                } else {
                    dock.add(entry.key);
                }
                saveDock(dock, entry.key);
            });
            menu.action(getString(R.string.menu_hide), () -> hide(entry));
        }
        menu.action(getString(R.string.menu_app_info),
                () -> launch(AppRepository.appInfoIntent(entry.key), entry.label));
        showMenu(menu);
    }

    private void saveDock(List<String> dock, String focusKey) {
        prefs.setDock(dock);
        rearrange();
        focusKey(focusKey);
    }

    private void hide(AppEntry entry) {
        int position = adapter.positionOf(entry.key);
        Set<String> hidden = prefs.hidden();
        hidden.add(entry.key);
        prefs.setHidden(hidden);
        List<String> dock = adapter.dockKeys();
        if (dock.remove(entry.key)) {
            prefs.setDock(dock);
        }
        rearrange();
        // Focus whatever slid into the hidden app's place.
        int target = Math.min(position, adapter.getItemCount() - 1);
        grid.post(() -> focusPosition(adapter.isDock(target) || target >= adapter.dockRowSize()
                ? target : adapter.firstFocusablePosition()));
    }

    private void showLauncherSettings() {
        int[] rotationChoices = getResources().getIntArray(R.array.rotation_minutes);
        int[] screensaverChoices = getResources().getIntArray(R.array.screensaver_minutes);
        GlassMenu menu = new GlassMenu(this, getString(R.string.launcher_settings));
        boolean photos = theme.backgroundType == Theme.BackgroundType.PHOTOS;
        String folder = wallpaper.folderPath();
        if (folder != null && photos) {
            menu.subtitle(getString(R.string.wallpaper_hint, folder));
        }
        List<String> installed = themes.installedIds();
        if (installed.size() > 1) {
            menu.action(getString(R.string.setting_theme, theme.name), () -> {
                int index = installed.indexOf(theme.id);
                String next = installed.get((index + 1) % installed.size());
                if (themes.activate(next)) {
                    recreate();
                }
            });
        }
        if (photos) {
            menu.option(() -> getString(R.string.setting_background, getString(prefs.wallpaperEnabled()
                            ? R.string.background_photo : R.string.background_black)),
                    () -> {
                        prefs.setWallpaperEnabled(!prefs.wallpaperEnabled());
                        wallpaper.apply(prefs.wallpaperEnabled(), prefs.rotationMinutes());
                    });
            menu.option(() -> getString(R.string.setting_rotation,
                            getString(R.string.minutes, prefs.rotationMinutes())),
                    () -> {
                        prefs.setRotationMinutes(LauncherPrefs.next(rotationChoices, prefs.rotationMinutes()));
                        wallpaper.apply(prefs.wallpaperEnabled(), prefs.rotationMinutes());
                    });
        }
        menu.option(() -> getString(R.string.setting_screensaver, prefs.screensaverMinutes() == 0
                        ? getString(R.string.off) : getString(R.string.minutes, prefs.screensaverMinutes())),
                () -> prefs.setScreensaverMinutes(LauncherPrefs.next(screensaverChoices,
                        prefs.screensaverMinutes())));
        menu.action(getString(R.string.setting_hidden_apps, AppRepository.hiddenEntries(allApps,
                prefs.hidden()).size()), this::showHiddenApps);
        showMenu(menu);
    }

    private void showHiddenApps() {
        List<AppEntry> hiddenApps = AppRepository.hiddenEntries(allApps, prefs.hidden());
        GlassMenu menu = new GlassMenu(this, getString(R.string.hidden_apps))
                .subtitle(getString(hiddenApps.isEmpty() ? R.string.hidden_apps_empty : R.string.hidden_apps_hint));
        for (AppEntry entry : hiddenApps) {
            menu.action(entry.label, () -> {
                Set<String> hidden = prefs.hidden();
                hidden.remove(entry.key);
                prefs.setHidden(hidden);
                rearrange();
                focusKey(entry.key);
            });
        }
        showMenu(menu);
    }

    private void showMenu(GlassMenu menu) {
        if (openMenu != null) {
            openMenu.dismiss();
        }
        openMenu = menu;
        menu.onDismiss(() -> {
            if (openMenu == menu) {
                openMenu = null;
            }
            resetIdleTimer();
        });
        menu.show();
    }

    private void launch(Intent intent, CharSequence name) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, getString(R.string.launch_failed, name), Toast.LENGTH_SHORT).show();
        }
    }

    private void launchFirst(Intent[] intents) {
        for (Intent intent : intents) {
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // Not on this build; try the next screen.
            }
        }
    }

    private void reload() {
        Context appContext = getApplicationContext();
        loader.execute(() -> {
            Map<String, AppEntry> apps = new AppRepository(appContext).loadAll();
            mainHandler.post(() -> {
                if (isDestroyed()) {
                    return;
                }
                boolean firstLoad = allApps.isEmpty();
                allApps = apps;
                rearrange();
                if (firstLoad) {
                    grid.post(this::focusFirst);
                }
            });
        });
    }

    private void rearrange() {
        adapter.submit(AppRepository.arrange(allApps, prefs.dock(), prefs.hidden(), dockCapacity));
    }

    private void focusFirst() {
        focusPosition(adapter.firstFocusablePosition());
    }

    private void focusKey(String key) {
        grid.post(() -> focusPosition(adapter.positionOf(key)));
    }

    /** Focuses an item, first bringing it into the laid-out range if it is off screen. */
    private void focusPosition(int position) {
        if (position == RecyclerView.NO_POSITION) {
            return;
        }
        RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(position);
        if (holder != null) {
            holder.itemView.requestFocus();
            return;
        }
        layoutManager.scrollToPosition(position);
        grid.post(() -> {
            RecyclerView.ViewHolder scrolled = grid.findViewHolderForAdapterPosition(position);
            if (scrolled != null) {
                scrolled.itemView.requestFocus();
            }
        });
    }

    private void showHero(AppEntry entry) {
        if (entry == shownHero) {
            return;
        }
        shownHero = entry;
        long fade = Motion.duration(HERO_FADE_MS);
        heroTitle.animate().cancel();
        heroTitle.setText(entry.label);
        heroTitle.setAlpha(0f);
        heroTitle.animate().alpha(1f).setDuration(fade).setInterpolator(Motion.EASE_OUT).start();
        if (theme.layout == Theme.Layout.ROWS) {
            heroBackdrop.animate().cancel();
            heroBackdrop.setImageBitmap(entry.banner);
            heroBackdrop.setAlpha(0f);
            heroBackdrop.animate().alpha(BACKDROP_ALPHA).setDuration(fade).setInterpolator(Motion.EASE_OUT).start();
        }
    }

    /** Fades both layers at once so the result is right whichever one is on top. */
    private void crossfadeTint() {
        Integer wanted = pendingTint;
        if (wanted == null ? shownTint == null : wanted.equals(shownTint)) {
            return;
        }
        shownTint = wanted;
        View incoming = tintBack;
        View outgoing = tintFront;
        incoming.animate().cancel();
        outgoing.animate().cancel();
        outgoing.animate().alpha(0f).setDuration(CROSSFADE_MS).setInterpolator(Motion.EASE_OUT).start();
        if (wanted != null) {
            incoming.setBackground(Glow.radial(wanted, getResources().getDisplayMetrics().widthPixels));
            incoming.animate().alpha(1f).setDuration(Motion.duration(CROSSFADE_MS))
                    .setInterpolator(Motion.EASE_OUT).start();
        } else {
            incoming.animate().alpha(0f).setDuration(Motion.duration(CROSSFADE_MS))
                    .setInterpolator(Motion.EASE_OUT).start();
        }
        tintFront = incoming;
        tintBack = outgoing;
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }

    /** Colours, fonts, pills, header arrangement and hero content of the active theme. */
    private void applyTheme() {
        View root = findViewById(R.id.root);
        boolean drawnBackground = theme.backgroundType == Theme.BackgroundType.SOLID
                || theme.backgroundType == Theme.BackgroundType.GRADIENT;
        if (drawnBackground) {
            root.setBackground(painter.pageBackground());
        } else {
            root.setBackgroundColor(theme.background | 0xFF000000);
        }

        TextView greeting = findViewById(R.id.greeting);
        TextView clockTime = findViewById(R.id.clock_time);
        TextView clockSuffix = findViewById(R.id.clock_suffix);
        TextView date = findViewById(R.id.date);
        greeting.setTextColor(theme.textTertiary());
        clockTime.setTextColor(theme.text);
        clockSuffix.setTextColor(theme.textSecondary());
        date.setTextColor(theme.textSecondary());
        findViewById(R.id.header_divider).setBackgroundColor(Theme.withAlpha(theme.text, 0.2f));
        heroTitle.setTextColor(theme.text);
        ((TextView) findViewById(R.id.hero_clock_time)).setTextColor(theme.text);
        ((TextView) findViewById(R.id.hero_clock_suffix)).setTextColor(theme.textSecondary());
        ((TextView) findViewById(R.id.hero_clock_date)).setTextColor(theme.textSecondary());

        float headerClockSp;
        float heroClockSp;
        switch (theme.clockSize) {
            case SMALL:
                headerClockSp = 40;
                heroClockSp = 80;
                break;
            case LARGE:
                headerClockSp = 68;
                heroClockSp = 140;
                break;
            default:
                headerClockSp = 52;
                heroClockSp = 112;
                break;
        }
        clockTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, headerClockSp);
        ((TextView) findViewById(R.id.hero_clock_time)).setTextSize(TypedValue.COMPLEX_UNIT_SP, heroClockSp);
        findViewById(R.id.clock_row).setVisibility(theme.clockVisible ? View.VISIBLE : View.GONE);

        for (int id : new int[] {R.id.pill_inputs, R.id.pill_network, R.id.pill_settings}) {
            View pill = findViewById(id);
            pill.setBackground(painter.pillBackground());
            ((ImageView) pill.findViewById(R.id.pill_icon)).setImageTintList(painter.pillContent());
            ((TextView) pill.findViewById(R.id.pill_label)).setTextColor(painter.pillContent());
        }

        switch (theme.layout) {
            case ROWS:
                heroBackdrop.setVisibility(View.VISIBLE);
                heroBackdrop.setAlpha(0f);
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    float blur = painter.dp(BACKDROP_BLUR_DP);
                    heroBackdrop.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP));
                }
                View fade = findViewById(R.id.hero_fade);
                fade.setVisibility(View.VISIBLE);
                int base = theme.background | 0xFF000000;
                fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[] {base, Theme.withAlpha(base, 0.4f), Theme.withAlpha(base, 0f)}));
                break;
            case MINIMAL:
                // The big clock replaces the app name and the header clock.
                heroTitle.setVisibility(View.GONE);
                findViewById(R.id.hero_clock).setVisibility(theme.clockVisible ? View.VISIBLE : View.GONE);
                findViewById(R.id.header_info).setVisibility(View.GONE);
                hero.setAlpha(1f);
                break;
            case SIDEBAR:
                arrangeSidebar();
                break;
            default:
                break;
        }
        painter.applyFonts(root);
    }

    /** Header becomes a fixed panel on the left: clock and date on top, pills stacked at the bottom. */
    private void arrangeSidebar() {
        int margin = getResources().getDimensionPixelSize(R.dimen.screen_margin);
        int gap = getResources().getDimensionPixelSize(R.dimen.pill_gap);
        ViewGroup.LayoutParams headerParams = header.getLayoutParams();
        headerParams.width = dpToPx(SIDEBAR_WIDTH_DP);
        headerParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
        header.setLayoutParams(headerParams);
        header.setBackgroundColor(painter.surfaceFill());

        LinearLayout clockRow = findViewById(R.id.clock_row);
        clockRow.setOrientation(LinearLayout.VERTICAL);
        clockRow.setGravity(Gravity.START);
        findViewById(R.id.header_divider).setVisibility(View.GONE);

        LinearLayout pills = findViewById(R.id.header_pills);
        pills.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams pillsParams = (FrameLayout.LayoutParams) pills.getLayoutParams();
        pillsParams.gravity = Gravity.BOTTOM | Gravity.START;
        pillsParams.setMarginStart(margin);
        pillsParams.setMarginEnd(0);
        pillsParams.topMargin = 0;
        pillsParams.bottomMargin = margin;
        pills.setLayoutParams(pillsParams);
        for (int i = 0; i < pills.getChildCount(); i++) {
            View pill = pills.getChildAt(i);
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) pill.getLayoutParams();
            params.setMarginStart(0);
            params.topMargin = i == 0 ? 0 : gap;
            pill.setLayoutParams(params);
        }
    }
}
