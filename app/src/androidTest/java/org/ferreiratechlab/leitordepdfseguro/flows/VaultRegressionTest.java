package org.ferreiratechlab.leitordepdfseguro.flows;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import androidx.core.content.FileProvider;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.ferreiratechlab.leitordepdfseguro.AppTestBase;
import org.ferreiratechlab.leitordepdfseguro.R;
import org.ferreiratechlab.leitordepdfseguro.data.db.AppDatabase;
import org.ferreiratechlab.leitordepdfseguro.data.db.Migration_4_5;
import org.ferreiratechlab.leitordepdfseguro.data.model.Pdf;
import org.ferreiratechlab.leitordepdfseguro.ui.main.MainActivity;
import org.ferreiratechlab.leitordepdfseguro.ui.welcome.WelcomeActivity;
import org.ferreiratechlab.leitordepdfseguro.utils.EncryptionUtils;
import org.ferreiratechlab.leitordepdfseguro.utils.PinSecurityUtils;
import org.ferreiratechlab.leitordepdfseguro.utils.SessionKeyHolder;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class VaultRegressionTest extends AppTestBase {

    @Test
    public void importingTwoPdfsWithSameNameKeepsBoth() throws Exception {
        logIn();
        Uri first = sourceFile("pasta1", "conteudo A");
        Uri second = sourceFile("pasta2", "conteudo B");
        ClipData clip = ClipData.newRawUri("", first);
        clip.addItem(new ClipData.Item(second));
        Intent picked = new Intent();
        picked.setClipData(clip);
        picked.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        IntentFilter picker = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.addDataType("application/pdf");
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                picker, new Instrumentation.ActivityResult(Activity.RESULT_OK, picked), true);
        try {
            open(MainActivity.class);
            tap("add_pdf_fab");
            waitUntil("importar os dois PDFs", () -> db.pdfDao().getAllSync().size() == 2);
        } finally {
            instrumentation.removeMonitor(monitor);
        }

        Map<String, String> vault = new HashMap<>();
        for (Pdf pdf : db.pdfDao().getAllSync()) {
            vault.put(EncryptionUtils.decryptString(SessionKeyHolder.require(), pdf.title), decrypt(pdf));
            assertNull(pdf.getFilename());
        }
        assertEquals("conteudo A", vault.get("recibo.pdf"));
        assertEquals("conteudo B", vault.get("recibo (2).pdf"));
        waitUntil("apagar os temporários em claro", () -> {
            File[] leftovers = context.getCacheDir().listFiles((dir, name) -> name.startsWith("import_"));
            return leftovers != null && leftovers.length == 0;
        });
    }

    @Test
    public void reAuthDialogLocksOutAfterFiveWrongPins() throws Exception {
        logIn();
        open(MainActivity.class);
        waitFor("add_pdf_fab");
        openDeleteAllFromDrawer();
        for (int i = 0; i < 5; i++) typePin("000000");
        waitUntil("bloquear", () -> PinSecurityUtils.isLockedOut(prefs));

        typePin(PIN);
        instrumentation.waitForIdleSync();
        assertTrue("PIN correto não pode passar durante o bloqueio", isShown("dialog_dot_container"));
        assertTrue(PinSecurityUtils.isLockedOut(prefs));

        prefs.edit().putLong(PinSecurityUtils.PREF_LOCKOUT_UNTIL, 0).commit();
        typePin(PIN);
        waitFor(context.getString(R.string.delete_all_msg));
        assertEquals(0, prefs.getInt(PinSecurityUtils.PREF_FAILED_ATTEMPTS, 0));
    }

    @Test
    public void welcomeBiometricDialogLocksOutBeforeLogin() throws Exception {
        PinSecurityUtils.savePin(prefs, PIN);
        open(WelcomeActivity.class);
        tap("biometric_switch");
        waitFor("dialog_dot_container");
        for (int i = 0; i < 5; i++) typePin("000000");
        waitUntil("bloquear", () -> PinSecurityUtils.isLockedOut(prefs));

        typePin(PIN);
        instrumentation.waitForIdleSync();
        assertTrue("PIN correto não pode passar durante o bloqueio", isShown("dialog_dot_container"));
        assertFalse(SessionKeyHolder.isLoaded());
    }

    @Test
    public void metadataMigrationResumesAfterInterruptedRename() throws Exception {
        logIn();
        Pdf pdf = insertLegacyRow("extrato.pdf", "conteudo antigo");
        open(MainActivity.class);
        waitUntil("migrar", () -> onlyPdf().metadataVersion == 2);
        Pdf migrated = onlyPdf();
        assertEquals("conteudo antigo", decrypt(migrated));

        // Mesmo estado que sobra se o app morrer depois do rename e antes do update do banco.
        db.pdfDao().update(pdf);
        assertFalse(new File(pdf.uri).exists());
        open(MainActivity.class);
        waitUntil("retomar a migração", () -> onlyPdf().metadataVersion == 2);
        assertEquals(migrated.uri, onlyPdf().uri);
        assertEquals("conteudo antigo", decrypt(onlyPdf()));
        assertEquals("extrato.pdf", EncryptionUtils.decryptString(SessionKeyHolder.require(), onlyPdf().title));
    }

    @Test
    public void migration4To5ErasesPlaintextFilename() {
        String name = "migration-test";
        context.deleteDatabase(name);
        try (SQLiteDatabase old = context.openOrCreateDatabase(name, 0, null)) {
            old.execSQL("CREATE TABLE `Pdf` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `filename` TEXT, `uri` TEXT, "
                    + "`title` TEXT, `path` TEXT, `keyVersion` INTEGER NOT NULL DEFAULT 1, `metadataVersion` INTEGER NOT NULL DEFAULT 1)");
            old.execSQL("CREATE TABLE `SavedText` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `content` TEXT, `createdAt` INTEGER NOT NULL)");
            old.execSQL("INSERT INTO Pdf (filename, uri, title, keyVersion, metadataVersion) VALUES ('segredo.pdf', '/x.enc', 'cifrado', 2, 2)");
            old.setVersion(4);
        }
        AppDatabase migrated = Room.databaseBuilder(context, AppDatabase.class, name)
                .addMigrations(new Migration_4_5()).build();
        try {
            Pdf pdf = migrated.pdfDao().getAllSync().get(0);
            assertNull(pdf.getFilename());
            assertEquals("cifrado", pdf.title);
            assertEquals("/x.enc", pdf.uri);
        } finally {
            migrated.close();
            context.deleteDatabase(name);
        }
    }

    private void openDeleteAllFromDrawer() throws Exception {
        tap(context.getString(R.string.navigation_drawer_open));
        tap(context.getString(R.string.nav_delete_all));
        waitFor("dialog_dot_container");
    }

    private Uri sourceFile(String folder, String content) throws Exception {
        File dir = new File(context.getFilesDir(), folder);
        dir.mkdirs();
        File file = new File(dir, "recibo.pdf");
        write(file, content);
        return FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
    }

    private Pdf insertLegacyRow(String title, String content) throws Exception {
        File plain = new File(context.getCacheDir(), "plain");
        write(plain, content);
        File encrypted = new File(vaultDir, title + ".enc");
        EncryptionUtils.encryptFileWithKey(SessionKeyHolder.require(), plain, encrypted);
        Pdf pdf = new Pdf(encrypted.getAbsolutePath(), title);
        pdf.keyVersion = 2;
        db.pdfDao().insertAll(pdf);
        return onlyPdf();
    }

    private Pdf onlyPdf() {
        List<Pdf> pdfs = db.pdfDao().getAllSync();
        assertEquals(1, pdfs.size());
        return pdfs.get(0);
    }

    private String decrypt(Pdf pdf) throws Exception {
        File out = new File(context.getCacheDir(), "decrypted-test");
        EncryptionUtils.decryptFileWithKey(SessionKeyHolder.require(), new File(pdf.uri), out);
        return new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8);
    }

    private static void write(File file, String content) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
