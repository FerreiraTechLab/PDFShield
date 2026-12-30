package org.ferreiratechlab.leitordepdfseguro.ui.texts;

import android.content.Context;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.snackbar.Snackbar;

import org.ferreiratechlab.leitordepdfseguro.R;
import org.ferreiratechlab.leitordepdfseguro.utils.ClipboardCleaner;

/** Cópia com aviso de limpeza e escolha do tempo, compartilhadas pelas telas da Área Salva. */
final class ClipboardUi {

    private static final int NOTICE_DURATION_MS = 6_000;

    private ClipboardUi() {
    }

    /** @param anchor view acima da qual o aviso aparece, ou null para o rodapé da tela. */
    static void copyWithNotice(View root, @Nullable View anchor, String text) {
        Context context = root.getContext();
        ClipboardCleaner.copySensitive(context, text);

        int seconds = ClipboardCleaner.getDelaySeconds(context);
        boolean willClear = seconds != ClipboardCleaner.DISABLED;
        String message = willClear
                ? context.getString(R.string.copied_will_clear, formatDelay(context, seconds))
                : context.getString(R.string.copied_wont_clear);
        Snackbar snackbar = Snackbar.make(root, message, NOTICE_DURATION_MS)
                .setBackgroundTint(ContextCompat.getColor(context, R.color.primary_security))
                .setTextColor(ContextCompat.getColor(context, R.color.white))
                .setActionTextColor(ContextCompat.getColor(context, R.color.white))
                .setTextMaxLines(4)
                .setAction(R.string.clear_now, v -> {
                    ClipboardCleaner.clearNow(context);
                    Toast.makeText(context, R.string.clipboard_cleared, Toast.LENGTH_SHORT).show();
                });
        if (anchor != null) {
            snackbar.setAnchorView(anchor);
        }
        snackbar.show();
    }

    static void showDelayDialog(Context context) {
        int[] options = ClipboardCleaner.getDelayOptions();
        int current = ClipboardCleaner.getDelaySeconds(context);
        String[] labels = new String[options.length];
        int checked = -1;
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i] == ClipboardCleaner.DISABLED
                    ? context.getString(R.string.clipboard_clear_disabled)
                    : formatDelay(context, options[i]);
            if (options[i] == current) checked = i;
        }
        new AlertDialog.Builder(context, R.style.CustomDialogTheme)
                .setTitle(R.string.clipboard_clear_dialog_title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    ClipboardCleaner.setDelaySeconds(context, options[which]);
                    dialog.dismiss();
                    String message = options[which] == ClipboardCleaner.DISABLED
                            ? context.getString(R.string.clipboard_clear_disabled_msg)
                            : context.getString(R.string.clipboard_clear_enabled_msg, labels[which]);
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static String formatDelay(Context context, int seconds) {
        boolean inMinutes = seconds % 60 == 0;
        int amount = inMinutes ? seconds / 60 : seconds;
        return context.getResources().getQuantityString(
                inMinutes ? R.plurals.minutes : R.plurals.seconds, amount, amount);
    }
}
