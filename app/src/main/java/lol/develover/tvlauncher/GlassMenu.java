package lol.develover.tvlauncher;

import android.app.Dialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Supplier;

/** The launcher's only modal: a glass card with a title, an optional note and focusable rows. */
final class GlassMenu {

    private final Dialog dialog;
    private final LinearLayout rows;
    private final TextView subtitle;
    private final LayoutInflater inflater;

    GlassMenu(Context context, CharSequence title) {
        dialog = new Dialog(context, R.style.Theme_Launcher_Dialog);
        dialog.setContentView(R.layout.dialog_menu);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        ((TextView) dialog.findViewById(R.id.menu_title)).setText(title);
        subtitle = dialog.findViewById(R.id.menu_subtitle);
        rows = dialog.findViewById(R.id.menu_rows);
        inflater = LayoutInflater.from(dialog.getContext());
    }

    GlassMenu subtitle(CharSequence text) {
        subtitle.setText(text);
        subtitle.setVisibility(View.VISIBLE);
        return this;
    }

    /** A row that runs {@code action} and closes the menu. */
    GlassMenu action(CharSequence label, Runnable action) {
        TextView row = addRow(label);
        row.setOnClickListener(v -> {
            dialog.dismiss();
            action.run();
        });
        return this;
    }

    /** A row that stays open and redraws its label after each press, for cycling a setting. */
    GlassMenu option(Supplier<CharSequence> label, Runnable action) {
        TextView row = addRow(label.get());
        row.setOnClickListener(v -> {
            action.run();
            row.setText(label.get());
        });
        return this;
    }

    GlassMenu onDismiss(Runnable listener) {
        dialog.setOnDismissListener(d -> listener.run());
        return this;
    }

    void show() {
        dialog.show();
        if (rows.getChildCount() > 0) {
            rows.getChildAt(0).requestFocus();
        }
    }

    boolean isShowing() {
        return dialog.isShowing();
    }

    void dismiss() {
        dialog.dismiss();
    }

    private TextView addRow(CharSequence label) {
        TextView row = (TextView) inflater.inflate(R.layout.item_menu_row, rows, false);
        row.setText(label);
        rows.addView(row);
        return row;
    }
}
