package org.ferreiratechlab.leitordepdfseguro.utils;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;

/**
 * Copia um texto sensível e o apaga da área de transferência depois de um tempo. Usa um job do
 * sistema, e não um Handler, porque o usuário costuma sair do app logo após copiar: aí o processo
 * pode ser congelado ou encerrado, e um timer em memória nunca dispararia.
 */
public class ClipboardCleaner extends JobService {

    public static final long CLEAR_DELAY_MS = 45_000L;
    private static final long MAX_EXTRA_DELAY_MS = 5_000L;
    private static final int JOB_ID = 4501;

    /** Só para comparar enquanto o processo existir; nunca é entregue ao sistema com o job. */
    private static volatile String lastCopied;

    public static void copySensitive(Context context, String text) {
        copySensitive(context, text, CLEAR_DELAY_MS);
    }

    public static void copySensitive(Context context, String text, long clearDelayMs) {
        ClipData clip = ClipData.newPlainText("", text);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            // Android 13+: esconde o conteúdo na prévia de cópia do sistema
            // (ClipDescription.EXTRA_IS_SENSITIVE).
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        }
        clipboard(context).setPrimaryClip(clip);
        lastCopied = text;

        // Mesmo id: copiar de novo substitui o job anterior e reinicia a contagem.
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, ClipboardCleaner.class))
                .setMinimumLatency(clearDelayMs)
                .setOverrideDeadline(clearDelayMs + MAX_EXTRA_DELAY_MS)
                .build();
        ((JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE)).schedule(job);
    }

    public static void clearNow(Context context) {
        ClipboardManager clipboard = clipboard(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            clipboard.clearPrimaryClip();
        } else {
            clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
        }
        lastCopied = null;
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!userCopiedSomethingElse()) {
            clearNow(this);
        }
        lastCopied = null;
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    /**
     * No Android 10+ um app em segundo plano não pode ler a área de transferência, só escrever.
     * Sem como comparar, limpa mesmo assim: perder outro texto copiado é menos grave do que
     * deixar uma senha disponível.
     */
    private boolean userCopiedSomethingElse() {
        ClipData current = clipboard(this).getPrimaryClip();
        if (current == null || current.getItemCount() == 0 || lastCopied == null) {
            return false;
        }
        CharSequence text = current.getItemAt(0).getText();
        return text == null || !lastCopied.contentEquals(text);
    }

    private static ClipboardManager clipboard(Context context) {
        return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
    }
}
