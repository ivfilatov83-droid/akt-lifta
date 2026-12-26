package ru.inzhtehllift.akt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Оболочка приложения: акт открывается из assets через WebViewAssetLoader
 * (origin https://appassets.androidplatform.net — стабильное хранилище пакета актов),
 * а «Поделиться» и «Сохранить файл» уходят в нативные средства Android через мост AndroidBridge.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://appassets.androidplatform.net/assets/akt-lifta-app.html";
    private static final String DEFAULT_SUBJECT = "Акты освидетельствования лифтов";

    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);

        web.addJavascriptInterface(new Bridge(), "AndroidBridge");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                return loader.shouldInterceptRequest(req.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (u == null) {
                    return false;
                }
                if ("appassets.androidplatform.net".equals(u.getHost())) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                    toast("Не удалось открыть ссылку");
                }
                return true;
            }
        });

        // Без этого alert/confirm из HTML в WebView молча не показываются,
        // и кнопки «Сбросить» / «Очистить пакет» перестают работать.
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView view, String url, String message, final JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton("ОК", (d, w) -> result.confirm())
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton("Да", (d, w) -> result.confirm())
                        .setNegativeButton("Отмена", (d, w) -> result.cancel())
                        .show();
                return true;
            }
        });
        web.setBackgroundColor(0xFFFFFFFF);
        setContentView(web);
        web.loadUrl(START_URL);
    }

    @Override
    public void onBackPressed() {
        // Не закрываем приложение случайным нажатием: акт остаётся в форме.
        moveTaskToBack(true);
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static String mimeOf(String name) {
        String n = name == null ? "" : name.toLowerCase();
        if (n.endsWith(".zip")) {
            return "application/zip";
        }
        if (n.endsWith(".doc")) {
            return "application/msword";
        }
        if (n.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        if (n.endsWith(".pdf")) {
            return "application/pdf";
        }
        return "application/octet-stream";
    }

    private static String safeName(String name) {
        String n = (name == null || name.isEmpty()) ? "Акты.zip" : name;
        return n.replace('/', '_').replace('\\', '_').replace(':', '_').replace('"', '_');
    }

    private File writeTemp(String base64, String name) throws Exception {
        File dir = new File(getCacheDir(), "shares");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new Exception("нет доступа к папке файлов");
        }
        File f = new File(dir, safeName(name));
        byte[] data = Base64.decode(base64, Base64.DEFAULT);
        FileOutputStream out = new FileOutputStream(f);
        try {
            out.write(data);
        } finally {
            out.close();
        }
        return f;
    }

    private class Bridge {

        @JavascriptInterface
        public String appVersion() {
            return "1.0";
        }

        @JavascriptInterface
        public boolean isNative() {
            return true;
        }

        @JavascriptInterface
        public void toastMsg(String msg) {
            toast(msg);
        }

        /** Готовый архив (base64) → системное «Поделиться» с вложением. */
        @JavascriptInterface
        public void shareArchive(final String base64, final String name, final String subject, final String mailTo) {
            try {
                final File f = writeTemp(base64, name);
                final Uri uri = FileProvider.getUriForFile(
                        MainActivity.this, getPackageName() + ".fileprovider", f);
                final String subj = (subject == null || subject.isEmpty()) ? DEFAULT_SUBJECT : subject;

                final Intent send = new Intent(Intent.ACTION_SEND);
                send.setType(mimeOf(name));
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.putExtra(Intent.EXTRA_SUBJECT, subj);
                send.putExtra(Intent.EXTRA_TEXT,
                        subj + ". Получатель: " + (mailTo == null ? "" : mailTo) + ". Файл во вложении.");
                if (mailTo != null && mailTo.length() > 0) {
                    send.putExtra(Intent.EXTRA_EMAIL, new String[]{mailTo});
                }
                send.putExtra(Intent.EXTRA_TITLE, subj);
                send.setClipData(android.content.ClipData.newRawUri(subj, uri));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                final Intent chooser = Intent.createChooser(send, "Отправить архив");
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            startActivity(chooser);
                        } catch (Exception e) {
                            toast("Не нашлось приложения, чтобы отправить файл");
                        }
                    }
                });
            } catch (Exception e) {
                toast("Не удалось подготовить архив: " + e.getMessage());
            }
        }

        /** Сохранить файл в «Загрузки». */
        @JavascriptInterface
        public void saveFile(String base64, String name) {
            try {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                String fileName = safeName(name);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(fileName));
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri item = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (item == null) {
                        throw new Exception("система не дала сохранить файл");
                    }
                    OutputStream os = getContentResolver().openOutputStream(item);
                    if (os == null) {
                        throw new Exception("файл не открылся на запись");
                    }
                    try {
                        os.write(data);
                    } finally {
                        os.close();
                    }
                    toast("Сохранено в «Загрузки»: " + fileName);
                } else {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (dir == null) {
                        dir = getFilesDir();
                    }
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    File f = new File(dir, fileName);
                    FileOutputStream out = new FileOutputStream(f);
                    try {
                        out.write(data);
                    } finally {
                        out.close();
                    }
                    toast("Файл сохранён: " + f.getAbsolutePath());
                }
            } catch (Exception e) {
                toast("Не удалось сохранить файл: " + e.getMessage());
            }
        }

        /** Открыть почтовое приложение с готовой темой и текстом. */
        @JavascriptInterface
        public void openMail(String subject, String body, String mailTo) {
            try {
                String to = (mailTo == null) ? "" : mailTo;
                String subj = (subject == null) ? "" : subject;
                String text = (body == null) ? "" : body;
                Uri uri = Uri.parse("mailto:" + to + "?subject=" + Uri.encode(subj) + "&body=" + Uri.encode(text));
                Intent i = new Intent(Intent.ACTION_SENDTO, uri);
                startActivity(Intent.createChooser(i, "Написать письмо"));
            } catch (Exception e) {
                toast("Почтовое приложение не найдено");
            }
        }
    }
}
