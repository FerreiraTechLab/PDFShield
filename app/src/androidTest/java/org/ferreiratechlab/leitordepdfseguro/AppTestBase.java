package org.ferreiratechlab.leitordepdfseguro;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.app.job.JobScheduler;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.platform.app.InstrumentationRegistry;

import org.ferreiratechlab.leitordepdfseguro.data.db.AppDatabase;
import org.ferreiratechlab.leitordepdfseguro.utils.PinSecurityUtils;
import org.ferreiratechlab.leitordepdfseguro.utils.SessionKeyHolder;
import org.junit.Before;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.Assume.assumeTrue;

/**
 * Base dos testes que abrem as telas de verdade. Eles APAGAM os dados do app instalado, por
 * isso só rodam em emulador. Usa a árvore de acessibilidade para tocar na tela, o que alcança
 * também diálogos e menus.
 */
public abstract class AppTestBase {

    protected static final String PIN = "135790";
    private static final long TIMEOUT_MS = 15_000;

    protected final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    protected final Context context = instrumentation.getTargetContext();
    protected final UiAutomation ui = instrumentation.getUiAutomation();
    protected final SharedPreferences prefs = context.getSharedPreferences("AuthPrefs", Context.MODE_PRIVATE);
    protected final AppDatabase db = AppDatabase.getInstance(context);
    protected final File vaultDir = new File(context.getExternalFilesDir(null), "EncryptedPDFs");

    @Before
    public void resetApp() {
        assumeTrue("Apaga os dados do app: só roda em emulador",
                Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"));
        prefs.edit().clear().commit();
        context.getSharedPreferences("Settings", Context.MODE_PRIVATE).edit().clear().commit();
        ((JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancelAll();
        db.clearAllTables();
        SessionKeyHolder.clear();
        deleteFiles(vaultDir);
        deleteFiles(context.getCacheDir());
        vaultDir.mkdirs();
    }

    private static void deleteFiles(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isFile()) file.delete();
        }
    }

    /** Configura o PIN e carrega a chave, como se o usuário já tivesse feito login. */
    protected void logIn() throws Exception {
        PinSecurityUtils.savePin(prefs, PIN);
        SessionKeyHolder.set(PinSecurityUtils.createAndWrapDekForPin(prefs, PIN));
    }

    protected void open(Class<?> activity) {
        context.startActivity(new Intent(context, activity)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    protected static void waitUntil(String what, Callable<Boolean> condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + TIMEOUT_MS;
        while (!condition.call()) {
            if (SystemClock.uptimeMillis() > deadline) throw new AssertionError("Tempo esgotado: " + what);
            SystemClock.sleep(50);
        }
    }

    private List<AccessibilityNodeInfo> findVisible(String idOrText) {
        List<AccessibilityNodeInfo> visible = new ArrayList<>();
        AccessibilityNodeInfo root = ui.getRootInActiveWindow();
        if (root == null) return visible;
        List<AccessibilityNodeInfo> nodes =
                root.findAccessibilityNodeInfosByViewId(context.getPackageName() + ":id/" + idOrText);
        if (nodes.isEmpty()) nodes = root.findAccessibilityNodeInfosByText(idOrText);
        for (AccessibilityNodeInfo node : nodes) {
            if (node.isVisibleToUser()) visible.add(node);
        }
        return visible;
    }

    protected boolean isShown(String idOrText) {
        return !findVisible(idOrText).isEmpty();
    }

    protected void waitFor(String idOrText) throws Exception {
        waitUntil("esperando " + idOrText, () -> isShown(idOrText));
    }

    /** Toca no elemento com este id de view ou, se não houver, com este texto. */
    protected void tap(String idOrText) throws Exception {
        waitUntil("tocando em " + idOrText, () -> {
            // O mesmo texto pode aparecer antes num rótulo não clicável (ex.: mensagem do diálogo).
            for (AccessibilityNodeInfo node : findVisible(idOrText)) {
                while (node != null && !node.isClickable()) node = node.getParent();
                if (node != null && node.isEnabled()
                        && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
            return false;
        });
    }

    /** Toca em Adicionar respondendo ao seletor de arquivos do sistema com estes PDFs. */
    protected void startImport(Uri... pdfs) throws Exception {
        ClipData clip = ClipData.newRawUri("", pdfs[0]);
        for (int i = 1; i < pdfs.length; i++) clip.addItem(new ClipData.Item(pdfs[i]));
        Intent picked = new Intent();
        picked.setClipData(clip);
        IntentFilter picker = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.addDataType("application/pdf");
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                picker, new Instrumentation.ActivityResult(Activity.RESULT_OK, picked), true);
        try {
            tap("add_pdf_fab");
            waitUntil("abrir o seletor", () -> monitor.getHits() > 0);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    protected void typePin(String pin) throws Exception {
        for (char digit : pin.toCharArray()) tap("btn" + digit);
    }

    /** PDF simples de conteúdo fictício. */
    protected static void writePdf(File file, String title, String... lines) throws Exception {
        PdfDocument document = new PdfDocument();
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(28);
        page.getCanvas().drawText(title, 50, 90, paint);
        paint.setTextSize(15);
        for (int i = 0; i < lines.length; i++) page.getCanvas().drawText(lines[i], 50, 140 + i * 26, paint);
        document.finishPage(page);
        try (FileOutputStream out = new FileOutputStream(file)) {
            document.writeTo(out);
        } finally {
            document.close();
        }
    }
}
