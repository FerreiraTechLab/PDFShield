package org.ferreiratechlab.leitordepdfseguro;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.ferreiratechlab.leitordepdfseguro.data.model.Pdf;
import org.ferreiratechlab.leitordepdfseguro.data.model.SavedText;
import org.ferreiratechlab.leitordepdfseguro.ui.home.HomeActivity;
import org.ferreiratechlab.leitordepdfseguro.ui.main.MainActivity;
import org.ferreiratechlab.leitordepdfseguro.ui.texts.TextNoteActivity;
import org.ferreiratechlab.leitordepdfseguro.ui.texts.TextsActivity;
import org.ferreiratechlab.leitordepdfseguro.ui.welcome.WelcomeActivity;
import org.ferreiratechlab.leitordepdfseguro.utils.EncryptionUtils;
import org.ferreiratechlab.leitordepdfseguro.utils.SessionKeyHolder;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;

/**
 * Percorre o app com dados fictícios e salva as capturas usadas em docs/screenshots.
 *
 * O FLAG_SECURE é removido aqui, de fora, só enquanto este teste roda. O app em si (debug ou
 * release) não tem nenhuma opção para desligá-lo, e assim deve continuar.
 */
@RunWith(AndroidJUnit4.class)
public class ScreenshotTest extends AppTestBase {

    private final File outputDir = context.getExternalFilesDir("screenshots");
    private final Application app = (Application) context.getApplicationContext();
    private final Application.ActivityLifecycleCallbacks allowScreenshots = new Application.ActivityLifecycleCallbacks() {
        // "Post" porque algumas telas religam a flag dentro do próprio onResume.
        @Override public void onActivityPostResumed(@NonNull Activity activity) {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) {}
        @Override public void onActivityStarted(@NonNull Activity activity) {}
        @Override public void onActivityResumed(@NonNull Activity activity) {}
        @Override public void onActivityPaused(@NonNull Activity activity) {}
        @Override public void onActivityStopped(@NonNull Activity activity) {}
        @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {}
        @Override public void onActivityDestroyed(@NonNull Activity activity) {}
    };

    @Before
    public void allowScreenshots() {
        app.registerActivityLifecycleCallbacks(allowScreenshots);
    }

    @After
    public void restoreProtection() {
        app.unregisterActivityLifecycleCallbacks(allowScreenshots);
    }

    @Test
    public void captureScreens() throws Exception {
        open(WelcomeActivity.class);
        waitFor("setup_title");
        typePin("135");
        capture("01-criar-pin");

        logIn();
        seedPdf("Contrato de aluguel.pdf");
        seedPdf("Comprovante de residência.pdf");
        seedPdf("Exame de sangue.pdf");
        seedText("https://example.com/documentacao");
        seedText("Lista de compras: café, pão, leite");
        seedText("Lembrar de renovar o seguro do carro em março");

        open(WelcomeActivity.class);
        waitFor("authenticate_button");
        capture("02-boas-vindas");
        tap("authenticate_button");
        waitFor("dot_container");
        typePin("1357");
        capture("03-digitar-pin");
        typePin("90");
        waitFor("card_pdfs");
        capture("04-inicio");

        open(MainActivity.class);
        waitFor("Contrato de aluguel.pdf");
        capture("05-lista-de-pdfs");
        tap(context.getString(R.string.navigation_drawer_open));
        waitFor(context.getString(R.string.nav_delete_all));
        capture("06-menu");
        tap(context.getString(R.string.nav_delete_all));
        waitFor("dialog_dot_container");
        capture("07-confirmar-pin");

        open(MainActivity.class);
        tap("Contrato de aluguel.pdf");
        waitFor("pageIndicator");
        waitFor("1/1");
        capture("08-leitor");

        open(TextsActivity.class);
        waitFor("Lista de compras: café, pão, leite");
        capture("09-textos");
        open(TextNoteActivity.class);
        waitFor("note_edit_text");
        capture("10-nota-longa");

        File duplicate = new File(context.getCacheDir(), "Contrato de aluguel.pdf");
        writePdf(duplicate, "Contrato de aluguel");
        open(MainActivity.class);
        startImport(FileProvider.getUriForFile(context, context.getPackageName() + ".provider", duplicate));
        waitFor(context.getString(R.string.duplicate_rename));
        capture("11-nome-repetido");
        tap(context.getString(R.string.duplicate_skip));

        SystemClock.sleep(4_000); // o Toast da importação sairia nas próximas capturas
        open(TextsActivity.class);
        waitFor("add_text_fab");
        tap(context.getString(R.string.navigation_drawer_open));
        tap(context.getString(R.string.nav_clipboard_clear));
        waitFor(context.getString(R.string.clipboard_clear_dialog_title));
        capture("12-tempo-de-limpeza");
        tap(context.getString(R.string.cancel));
        tap("Lista de compras: café, pão, leite");
        waitFor(context.getString(R.string.clear_now));
        capture("13-aviso-de-limpeza");
        open(HomeActivity.class);
    }

    private void seedPdf(String title) throws Exception {
        File plain = File.createTempFile("seed", ".pdf", context.getCacheDir());
        writePdf(plain, title.replace(".pdf", ""), "Documento fictício, criado apenas para", "demonstrar o leitor do PDF Shield.");
        File encrypted = new File(vaultDir, UUID.randomUUID() + ".enc");
        EncryptionUtils.encryptFileWithKey(SessionKeyHolder.require(), plain, encrypted);
        Pdf pdf = new Pdf(encrypted.getAbsolutePath(), EncryptionUtils.encryptString(SessionKeyHolder.require(), title));
        pdf.keyVersion = 2;
        pdf.metadataVersion = 2;
        db.pdfDao().insertAll(pdf);
    }

    private void seedText(String text) throws Exception {
        db.textDao().insert(new SavedText(
                EncryptionUtils.encryptString(SessionKeyHolder.require(), text), System.currentTimeMillis()));
    }

    private void capture(String name) throws Exception {
        instrumentation.waitForIdleSync();
        SystemClock.sleep(900); // fim das animações
        Bitmap bitmap = ui.takeScreenshot();
        if (bitmap == null) throw new AssertionError("Captura recusada em " + name);
        try (FileOutputStream out = new FileOutputStream(new File(outputDir, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
