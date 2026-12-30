package org.ferreiratechlab.leitordepdfseguro.utils;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PersistableBundle;

/**
 * Copia um texto sensível e o apaga da área de transferência depois de um tempo. Usa um job do
 * sistema, e não um Handler, porque o usuário costuma sair do app logo após copiar: aí o processo
 * pode ser congelado ou encerrado, e um timer em memória nunca dispararia.
 */
public class ClipboardCleaner extends JobService {

    public static final int DISABLED = 0;
    /** Opções oferecidas ao usuário, em segundos. */
    private static final int[] DELAY_OPTIONS = {15, 30, 45, 60, 120, 300, DISABLED};
    private static final int DEFAULT_DELAY_SECONDS = 45;
    private static final String PREFS_NAME = "Settings";
    private static final String PREF_DELAY_SECONDS = "ClipboardClearSeconds";

    private static final long MAX_EXTRA_DELAY_MS = 5_000L;
    private static final int JOB_ID = 4501;

    /** Só para comparar enquanto o processo existir; nunca é entregue ao sistema com o job. */
    private static volatile String lastCopied;

    public static int[] getDelayOptions() {
        return DELAY_OPTIONS.clone();
    }

    /** Tempo escolhido pelo usuário, ou {@link #DISABLED}. */
    public static int getDelaySeconds(Context context) {
        return settings(context).getInt(PREF_DELAY_SECONDS, DEFAULT_DELAY_SECONDS);
    }

    /** Vale para as próximas cópias; desativar também cancela uma limpeza já agendada. */
    public static void setDelaySeconds(Context context, int seconds) {
        settings(context).edit().putInt(PREF_DELAY_SECONDS, seconds).apply();
        if (seconds == DISABLED) {
            scheduler(context).cancel(JOB_ID);
        }
    }

    public static void copySensitive(Context context, String text) {
        copySensitive(context, text, getDelaySeconds(context) * 1000L);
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

        if (clearDelayMs == DISABLED) {
            // Uma limpeza pendente da cópia anterior apagaria esta.
            scheduler(context).cancel(JOB_ID);
            return;
        }
        // Mesmo id: copiar de novo substitui o job anterior e reinicia a contagem.
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, ClipboardCleaner.class))
                .setMinimumLatency(clearDelayMs)
                .setOverrideDeadline(clearDelayMs + MAX_EXTRA_DELAY_MS)
                .build();
        scheduler(context).schedule(job);
    }

    /** Limpa imediatamente e cancela a limpeza agendada, que não tem mais o que apagar. */
    public static void clearNow(Context context) {
        scheduler(context).cancel(JOB_ID);
        clear(context);
    }

    private static void clear(Context context) {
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
            clear(this);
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

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private static JobScheduler scheduler(Context context) {
        return (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    private static ClipboardManager clipboard(Context context) {
        return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
    }
}
