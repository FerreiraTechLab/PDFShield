package org.ferreiratechlab.leitordepdfseguro.flows;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.ferreiratechlab.leitordepdfseguro.AppTestBase;
import org.ferreiratechlab.leitordepdfseguro.ui.main.MainActivity;
import org.ferreiratechlab.leitordepdfseguro.utils.ClipboardCleaner;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ClipboardCleanerTest extends AppTestBase {

    private final ClipboardManager clipboard =
            (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);

    @Test
    public void clearsAfterUserLeavesTheApp() throws Exception {
        openApp();
        ClipboardCleaner.copySensitive(context, "senha-secreta", 3_000);
        assertEquals("senha-secreta", clipboardText());

        ui.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        waitUntil("rodar a limpeza", () -> !isCleanupPending());

        openApp();
        assertNull(clipboardText());
    }

    @Test
    public void keepsSomethingElseCopiedWhileAppIsOpen() throws Exception {
        openApp();
        ClipboardCleaner.copySensitive(context, "senha-secreta", 3_000);
        clipboard.setPrimaryClip(ClipData.newPlainText("", "outro texto"));

        waitUntil("rodar a limpeza", () -> !isCleanupPending());
        instrumentation.waitForIdleSync();
        assertEquals("outro texto", clipboardText());
    }

    private void openApp() throws Exception {
        logIn();
        open(MainActivity.class);
        waitFor("add_pdf_fab");
        // Só o app em foco pode ler a área de transferência.
        instrumentation.waitForIdleSync();
    }

    private boolean isCleanupPending() {
        return !((android.app.job.JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE))
                .getAllPendingJobs().isEmpty();
    }

    private String clipboardText() {
        ClipData clip = clipboard.getPrimaryClip();
        return clip == null ? null : String.valueOf(clip.getItemAt(0).getText());
    }
}
