package my.gov.rela.hbh;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {
    // Alamat sistem. Tukar di sini jika alamat berubah.
    static final String ALAMAT = "https://relasistem.github.io/hibrid/";
    static final String HOS = "relasistem.github.io";
    static final int MINTA_FAIL = 7;

    WebView web;
    View luar, progres;
    ValueCallback<Uri[]> panggilFail;

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        setContentView(R.layout.main);
        web = findViewById(R.id.web);
        luar = findViewById(R.id.luar);
        progres = findViewById(R.id.progres);
        findViewById(R.id.cuba).setOnClickListener(v -> { luar.setVisibility(View.GONE); web.reload(); });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " HBHApp/1.0");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setBackgroundColor(0xFF0B1022);

        web.addJavascriptInterface(new Jambatan(), "HBHApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String skema = u.getScheme() == null ? "" : u.getScheme();
                String hos = u.getHost() == null ? "" : u.getHost();
                // Halaman sistem sendiri kekal dalam app
                if (("https".equals(skema) || "http".equals(skema)) && hos.equals(HOS)) return false;
                // WhatsApp, fail lampiran, pautan luar: buka dengan app yang sesuai
                bukaLuar(u);
                return true;
            }
            @Override
            public void onPageStarted(WebView v, String url, Bitmap f) { progres.setVisibility(View.VISIBLE); }
            @Override
            public void onPageFinished(WebView v, String url) { progres.setVisibility(View.GONE); }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) luar.setVisibility(View.VISIBLE);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (panggilFail != null) panggilFail.onReceiveValue(null);
                panggilFail = cb;
                try {
                    startActivityForResult(p.createIntent(), MINTA_FAIL);
                } catch (ActivityNotFoundException e) {
                    panggilFail = null;
                    Toast.makeText(MainActivity.this, "Tiada app untuk memilih fail", Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
        });

        web.setDownloadListener((url, ua, cd, mime, len) -> {
            try {
                DownloadManager.Request q = new DownloadManager.Request(Uri.parse(url));
                String nama = URLUtil.guessFileName(url, cd, mime);
                q.setMimeType(mime);
                q.addRequestHeader("User-Agent", ua);
                q.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                q.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nama);
                ((DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(q);
                Toast.makeText(this, "Memuat turun " + nama, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                bukaLuar(Uri.parse(url));
            }
        });

        if (simpanan != null) web.restoreState(simpanan);
        else web.loadUrl(ALAMAT);
    }

    void bukaLuar(Uri u) {
        try {
            Intent i;
            if ("intent".equals(u.getScheme())) i = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME);
            else i = new Intent(Intent.ACTION_VIEW, u);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Tidak dapat membuka pautan", Toast.LENGTH_SHORT).show();
        }
    }

    // Dipanggil oleh index.html: window.HBHApp.print()
    class Jambatan {
        @JavascriptInterface
        public void print() {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                PrintDocumentAdapter asal = web.createPrintDocumentAdapter("Sistem HBH");
                PrintDocumentAdapter balut = new PrintDocumentAdapter() {
                    @Override public void onStart() { asal.onStart(); }
                    @Override public void onLayout(PrintAttributes o, PrintAttributes n, android.os.CancellationSignal c, LayoutResultCallback cb, Bundle b) { asal.onLayout(o, n, c, cb, b); }
                    @Override public void onWrite(android.print.PageRange[] p, android.os.ParcelFileDescriptor d, android.os.CancellationSignal c, WriteResultCallback cb) { asal.onWrite(p, d, c, cb); }
                    @Override public void onFinish() {
                        asal.onFinish();
                        web.evaluateJavascript("dispatchEvent(new Event('afterprint'))", null);
                    }
                };
                pm.print("Sistem HBH", balut, new PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
            });
        }
        @JavascriptInterface
        public boolean dalamApp() { return true; }
    }

    @Override
    protected void onActivityResult(int kod, int hasil, Intent data) {
        if (kod == MINTA_FAIL) {
            if (panggilFail != null) panggilFail.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(hasil, data));
            panggilFail = null;
            return;
        }
        super.onActivityResult(kod, hasil, data);
    }

    @Override
    public void onBackPressed() {
        if (luar.getVisibility() == View.VISIBLE) { super.onBackPressed(); return; }
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    @Override
    protected void onPause() { super.onPause(); CookieManager.getInstance().flush(); }
}
