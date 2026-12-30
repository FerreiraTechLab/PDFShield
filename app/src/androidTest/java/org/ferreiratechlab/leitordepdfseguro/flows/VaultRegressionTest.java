package org.ferreiratechlab.leitordepdfseguro.flows;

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
    public void duplicateNameRenameKeepsBoth() throws Exception {
        importTwoWithSameName(R.string.duplicate_rename);
        waitUntil("importar os dois PDFs", () -> vaultContents().size() == 2);
        assertEquals("conteudo A", vaultContents().get("recibo.pdf"));
        assertEquals("conteudo B", vaultContents().get("recibo (2).pdf"));
        assertNoPlaintextLeftInCache();

        // Já no cofre, em outra importação: pula o "(2)" que está em uso.
        startImport(sourceFile("pasta3", "conteudo C"));
        tap(context.getString(R.string.duplicate_rename));
        waitUntil("importar o terceiro PDF", () -> vaultContents().size() == 3);
        assertEquals("conteudo C", vaultContents().get("recibo (3).pdf"));
    }

    @Test
    public void duplicateNameReplaceKeepsOnlyTheNewOne() throws Exception {
        importTwoWithSameName(R.string.duplicate_replace);
        waitUntil("substituir", () -> "conteudo B".equals(vaultContents().get("recibo.pdf")));
        assertEquals(1, vaultContents().size());
        assertNoPlaintextLeftInCache();
    }

    @Test
    public void duplicateNameSkipLeavesVaultAndOriginalUntouched() throws Exception {
        importTwoWithSameName(R.string.duplicate_skip);
        assertNoPlaintextLeftInCache();
        assertEquals(1, vaultContents().size());
        assertEquals("conteudo A", vaultContents().get("recibo.pdf"));
        assertEquals("conteudo B", read(new File(context.getFilesDir(), "pasta2/recibo.pdf")));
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

    private void importTwoWithSameName(int choice) throws Exception {
        logIn();
        open(MainActivity.class);
        startImport(sourceFile("pasta1", "conteudo A"), sourceFile("pasta2", "conteudo B"));
        tap(context.getString(choice));
    }

    /** Conteúdo decifrado de cada PDF do cofre, por nome de exibição. */
    private Map<String, String> vaultContents() throws Exception {
        Map<String, String> contents = new HashMap<>();
        for (Pdf pdf : db.pdfDao().getAllSync()) {
            assertNull(pdf.getFilename());
            contents.put(EncryptionUtils.decryptString(SessionKeyHolder.require(), pdf.title), decrypt(pdf));
        }
        return contents;
    }

    private void assertNoPlaintextLeftInCache() throws Exception {
        waitUntil("apagar os temporários em claro", () -> {
            File[] leftovers = context.getCacheDir().listFiles((dir, name) -> name.startsWith("import_"));
            return leftovers != null && leftovers.length == 0;
        });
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
        return read(out);
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void write(File file, String content) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
