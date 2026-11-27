package lol.develover.tvlauncher;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/** Draws the tray behind the dock row (in the theme's material and shape) and spaces the grid away from it. */
final class DockDecoration extends RecyclerView.ItemDecoration {

    private final GridAdapter adapter;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tray = new RectF();
    private final float padding;
    private final float radius;
    private final int gap;
    /** Layouts without a tray still keep the gap below the dock row. */
    private final boolean drawTray;

    DockDecoration(Context context, GridAdapter adapter, ThemePainter painter, boolean drawTray) {
        this.adapter = adapter;
        this.drawTray = drawTray;
        Resources res = context.getResources();
        padding = res.getDimension(R.dimen.dock_padding);
        radius = painter.dockRadius();
        gap = res.getDimensionPixelSize(R.dimen.dock_gap);
        fill.setColor(painter.surfaceFill());
        stroke.setColor(painter.surfaceStroke());
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(res.getDimension(R.dimen.dock_stroke));
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
            @NonNull RecyclerView.State state) {
        int position = parent.getChildAdapterPosition(view);
        if (position != RecyclerView.NO_POSITION && position < adapter.dockRowSize()) {
            outRect.bottom = gap;
        }
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (!drawTray) {
            return;
        }
        boolean found = false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int position = parent.getChildAdapterPosition(child);
            if (position == RecyclerView.NO_POSITION || position >= adapter.dockRowSize()) {
                continue;
            }
            if (!found) {
                tray.set(child.getLeft(), child.getTop(), child.getRight(), child.getBottom());
                found = true;
            } else {
                tray.union(child.getLeft(), child.getTop(), child.getRight(), child.getBottom());
            }
        }
        if (!found) {
            return;
        }
        tray.inset(-padding, -padding);
        canvas.drawRoundRect(tray, radius, radius, fill);
        canvas.drawRoundRect(tray, radius, radius, stroke);
    }
}
