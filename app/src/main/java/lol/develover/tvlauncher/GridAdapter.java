package lol.develover.tvlauncher;

import android.content.Context;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * Dock row first (its apps, then a filler that completes the row), then the grid. The tray behind
 * the dock is drawn by {@link DockDecoration}.
 */
final class GridAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    interface Listener {
        void onEntryFocused(AppEntry entry, int position, boolean inDock);

        void onEntryClicked(AppEntry entry);

        void onEntryMenu(AppEntry entry, boolean inDock);
    }

    private static final int TYPE_APP = 0;
    private static final int TYPE_DOCK_APP = 1;
    private static final int TYPE_DOCK_FILLER = 2;
    private static final long FILLER_ID = Long.MIN_VALUE;
    private static final long FOCUS_ANIMATION_MS = 180;
    /** Focus shadow on light themes: soft black instead of the white glow. */
    private static final int LIGHT_PAGE_SHADOW = 0x66000000;

    private final List<AppEntry> dock = new ArrayList<>();
    private final List<AppEntry> others = new ArrayList<>();
    private final Listener listener;
    private final int columns;
    private final int capacity;
    private final int cardHeight;
    private final ThemePainter painter;
    private final float focusScale;
    private final float focusLift;
    private final int glowColor;
    /** Dock apps hide their label when the layout shows the focused name in large type instead. */
    private final boolean dockShowsLabels;

    GridAdapter(Context context, Listener listener, ThemePainter painter, int columns, int capacity,
            int cardHeight, boolean dockShowsLabels) {
        this.listener = listener;
        this.painter = painter;
        this.columns = columns;
        this.capacity = capacity;
        this.cardHeight = cardHeight;
        this.dockShowsLabels = dockShowsLabels;
        this.focusScale = painter.focusScale();
        this.focusLift = painter.focusLift();
        // LIFT casts a white glow like the original design (a dark shadow on light pages, where
        // white would vanish); GLOW uses the theme accent.
        if (painter.theme.focus == Theme.Focus.GLOW) {
            this.glowColor = painter.focusColor();
        } else {
            this.glowColor = painter.theme.isLight() ? LIGHT_PAGE_SHADOW : context.getColor(R.color.card_glow);
        }
        setHasStableIds(true);
    }

    private boolean labelAlwaysShown() {
        return painter.theme.labels == Theme.Labels.ALWAYS;
    }

    void submit(AppRepository.Result result) {
        dock.clear();
        dock.addAll(result.dock);
        others.clear();
        others.addAll(result.others);
        notifyDataSetChanged();
    }

    List<String> dockKeys() {
        List<String> keys = new ArrayList<>();
        for (AppEntry entry : dock) {
            keys.add(entry.key);
        }
        return keys;
    }

    int dockCount() {
        return dock.size();
    }

    private boolean hasFiller() {
        return dock.size() < columns;
    }

    /** Adapter positions taken by the dock row, filler included. */
    int dockRowSize() {
        return dock.size() + (hasFiller() ? 1 : 0);
    }

    int spanSize(int position) {
        return hasFiller() && position == dock.size() ? columns - dock.size() : 1;
    }

    boolean isDock(int position) {
        return position < dock.size();
    }

    /** First position that can take focus, or {@link RecyclerView#NO_POSITION} when there is none. */
    int firstFocusablePosition() {
        if (!dock.isEmpty()) {
            return 0;
        }
        return others.isEmpty() ? RecyclerView.NO_POSITION : dockRowSize();
    }

    int positionOf(String key) {
        for (int i = 0; i < dock.size(); i++) {
            if (dock.get(i).key.equals(key)) {
                return i;
            }
        }
        for (int i = 0; i < others.size(); i++) {
            if (others.get(i).key.equals(key)) {
                return dockRowSize() + i;
            }
        }
        return RecyclerView.NO_POSITION;
    }

    @Nullable
    private AppEntry entryAt(int position) {
        if (position < dock.size()) {
            return dock.get(position);
        }
        int index = position - dockRowSize();
        return index >= 0 && index < others.size() ? others.get(index) : null;
    }

    @Override
    public int getItemCount() {
        return dockRowSize() + others.size();
    }

    @Override
    public int getItemViewType(int position) {
        if (position < dock.size()) {
            return TYPE_DOCK_APP;
        }
        return hasFiller() && position == dock.size() ? TYPE_DOCK_FILLER : TYPE_APP;
    }

    @Override
    public long getItemId(int position) {
        AppEntry entry = entryAt(position);
        return entry == null ? FILLER_ID : entry.key.hashCode();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_DOCK_FILLER) {
            return new FillerHolder(inflater.inflate(R.layout.item_dock_hint, parent, false));
        }
        return new AppHolder(inflater.inflate(R.layout.item_app, parent, false), viewType == TYPE_DOCK_APP);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof FillerHolder) {
            // The hint only makes sense while there is room left to add apps.
            ((FillerHolder) holder).itemView.setVisibility(dock.size() < capacity ? View.VISIBLE : View.INVISIBLE);
            return;
        }
        AppEntry entry = entryAt(position);
        if (entry != null) {
            ((AppHolder) holder).bind(entry);
        }
    }

    private final class FillerHolder extends RecyclerView.ViewHolder {
        FillerHolder(View view) {
            super(view);
            view.getLayoutParams().height = cardHeight;
        }
    }

    private final class AppHolder extends RecyclerView.ViewHolder {
        final View card;
        final ImageView banner;
        final View ring;
        final TextView label;
        final boolean inDock;
        AppEntry entry;

        AppHolder(View view, boolean inDock) {
            super(view);
            this.inDock = inDock;
            card = view.findViewById(R.id.card);
            banner = view.findViewById(R.id.banner);
            ring = view.findViewById(R.id.ring);
            label = view.findViewById(R.id.label);
            card.getLayoutParams().height = cardHeight;
            card.setBackground(painter.cardShape());
            ring.setBackground(painter.cardRing());
            card.setClipToOutline(true);
            // A white shadow reads as a soft glow around the focused card.
            card.setOutlineAmbientShadowColor(glowColor);
            card.setOutlineSpotShadowColor(glowColor);
            boolean hasLabel = painter.theme.labels != Theme.Labels.NEVER && (!inDock || dockShowsLabels);
            label.setVisibility(hasLabel ? View.VISIBLE : View.GONE);
            label.setTextColor(painter.theme.text);
            label.setShadowLayer(4f, 0f, 1f, painter.labelShadow());
            painter.applyFonts(label);

            view.setOnClickListener(v -> {
                if (entry != null) {
                    listener.onEntryClicked(entry);
                }
            });
            view.setOnLongClickListener(v -> {
                if (entry != null) {
                    listener.onEntryMenu(entry, inDock);
                }
                return true;
            });
            view.setOnKeyListener((v, keyCode, event) -> {
                if (keyCode != KeyEvent.KEYCODE_MENU || entry == null) {
                    return false;
                }
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    listener.onEntryMenu(entry, inDock);
                }
                return true;
            });
            view.setOnFocusChangeListener((v, hasFocus) -> {
                animateFocus(hasFocus);
                int position = getBindingAdapterPosition();
                if (hasFocus && entry != null && position != RecyclerView.NO_POSITION) {
                    listener.onEntryFocused(entry, position, inDock);
                }
            });
        }

        void bind(AppEntry entry) {
            this.entry = entry;
            banner.setImageBitmap(entry.banner);
            label.setText(entry.label);
            itemView.setContentDescription(entry.label);
            boolean focused = itemView.hasFocus();
            float scale = focused ? focusScale : 1f;
            float lift = focused ? focusLift : 0f;
            card.setScaleX(scale);
            card.setScaleY(scale);
            card.setTranslationZ(lift);
            itemView.setTranslationZ(lift);
            ring.setAlpha(focused && painter.showsRing() ? 1f : 0f);
            label.setAlpha(focused || labelAlwaysShown() ? 1f : 0f);
        }

        private void animateFocus(boolean hasFocus) {
            float scale = hasFocus ? focusScale : 1f;
            float lift = hasFocus ? focusLift : 0f;
            float ringAlpha = hasFocus && painter.showsRing() ? 1f : 0f;
            float labelAlpha = hasFocus || labelAlwaysShown() ? 1f : 0f;
            long duration = Motion.duration(FOCUS_ANIMATION_MS);
            // The item's Z keeps a focused card above its neighbours; the card's Z casts the glow.
            itemView.animate().translationZ(lift).setDuration(duration)
                    .setInterpolator(Motion.EASE_OUT).start();
            card.animate().scaleX(scale).scaleY(scale).translationZ(lift)
                    .setDuration(duration).setInterpolator(Motion.focus()).start();
            ring.animate().alpha(ringAlpha).setDuration(duration).setInterpolator(Motion.EASE_OUT).start();
            label.animate().alpha(labelAlpha).setDuration(duration).setInterpolator(Motion.EASE_OUT).start();
        }
    }
}
