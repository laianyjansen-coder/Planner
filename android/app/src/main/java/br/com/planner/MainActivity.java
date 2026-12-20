package br.com.planner;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Abre o Planner (site no GitHub Pages) em tela cheia. Os dados vêm do Firebase. */
public class MainActivity extends Activity {

    private static final String SITE = "https://laianyjansen-coder.github.io/Planner/";
    private static final String HOST = "laianyjansen-coder.github.io";
    private static final int REQ_ARQUIVO = 21;
    private WebView web;
    private ValueCallback<Uri[]> arquivoEscolhido;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        web = new WebView(this);
        setContentView(web);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String h = uri.getHost();
                if (h != null && (h.equals(HOST) || h.endsWith("firebaseapp.com"))) return false;
                // Links externos (mapa, busca de capa, etc.) abrem no navegador
                try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (Exception ignorado) { }
                return true;
            }
        });

        // Escolher foto ou PDF para anexar
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (arquivoEscolhido != null) arquivoEscolhido.onReceiveValue(null);
                arquivoEscolhido = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_ARQUIVO);
                } catch (Exception e) {
                    arquivoEscolhido = null;
                    callback.onReceiveValue(null);
                    return false;
                }
                return true;
            }
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowContentAccess(true);
        s.setTextZoom(100);
        s.setUserAgentString(s.getUserAgentString() + " PlannerApp");

        if (estado != null) web.restoreState(estado);
        else web.loadUrl(SITE);
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        if (pedido == REQ_ARQUIVO) {
            if (arquivoEscolhido != null) arquivoEscolhido.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, dados));
            arquivoEscolhido = null;
            return;
        }
        super.onActivityResult(pedido, resultado, dados);
    }

    @Override
    protected void onSaveInstanceState(Bundle saida) {
        super.onSaveInstanceState(saida);
        web.saveState(saida);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
