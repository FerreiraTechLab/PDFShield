package org.ferreiratechlab.leitordepdfseguro.flows;

import android.accessibilityservice.AccessibilityService;
import android.app.job.JobScheduler;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.ferreiratechlab.leitordepdfseguro.AppTestBase;
import org.ferreiratechlab.leitordepdfseguro.R;
import org.ferreiratechlab.leitordepdfseguro.data.model.SavedText;
import org.ferreiratechlab.leitordepdfseguro.ui.main.MainActivity;
import org.ferreiratechlab.leitordepdfseguro.ui.texts.TextsActivity;
import org.ferreiratechlab.leitordepdfseguro.utils.ClipboardCleaner;
import org.ferreiratechlab.leitordepdfseguro.utils.EncryptionUtils;
import org.ferreiratechlab.leitordepdfseguro.utils.SessionKeyHolder;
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

    @Test
    public void userChoosesDelayAndSeesItWhenCopying() throws Exception {
        openTextsWithNote();
        chooseDelay(context.getResources().getQuantityString(R.plurals.seconds, 30, 30));
        assertEquals(30, ClipboardCleaner.getDelaySeconds(context));

        tap("minha nota");
        waitFor(context.getString(R.string.copied_will_clear,
                context.getResources().getQuantityString(R.plurals.seconds, 30, 30)));
        assertEquals("minha nota", clipboardText());
        assertEquals(30_000, scheduler().getAllPendingJobs().get(0).getMinLatencyMillis());

        tap(context.getString(R.string.clear_now));
        waitUntil("limpar agora", () -> clipboardText() == null);
        assertFalse(isCleanupPending());
    }

    @Test
    public void disablingKeepsTheCopiedText() throws Exception {
        openTextsWithNote();
        tap("minha nota");
        waitUntil("agendar", this::isCleanupPending);
        chooseDelay(context.getString(R.string.clipboard_clear_disabled));
        assertFalse("Desativar cancela a limpeza agendada", isCleanupPending());

        tap("minha nota");
        waitFor(context.getString(R.string.copied_wont_clear));
        assertFalse(isCleanupPending());
        assertEquals("minha nota", clipboardText());
    }

    private void openTextsWithNote() throws Exception {
        logIn();
        ClipboardCleaner.clearNow(context);
        db.textDao().insert(new SavedText(
                EncryptionUtils.encryptString(SessionKeyHolder.require(), "minha nota"), 1L));
        open(TextsActivity.class);
        waitFor("minha nota");
    }

    private void chooseDelay(String label) throws Exception {
        tap(context.getString(R.string.navigation_drawer_open));
        tap(context.getString(R.string.nav_clipboard_clear));
        waitFor(context.getString(R.string.clipboard_clear_dialog_title));
        tap(label);
        waitFor("add_text_fab");
    }

    private void openApp() throws Exception {
        logIn();
        open(MainActivity.class);
        waitFor("add_pdf_fab");
        // Só o app em foco pode ler a área de transferência.
        instrumentation.waitForIdleSync();
    }

    private boolean isCleanupPending() {
        return !scheduler().getAllPendingJobs().isEmpty();
    }

    private JobScheduler scheduler() {
        return (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    private String clipboardText() {
        ClipData clip = clipboard.getPrimaryClip();
        return clip == null ? null : String.valueOf(clip.getItemAt(0).getText());
    }
}
