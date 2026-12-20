package br.com.planner;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.Manifest;
import android.content.pm.PackageManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Abre o Planner (site no GitHub Pages) em tela cheia. Os dados vêm do Firebase. */
public class MainActivity extends Activity {

    static final String SITE = "https://laianyjansen-coder.github.io/Planner/";
    private static final String HOST = "laianyjansen-coder.github.io";
    private static final int REQ_ARQUIVO = 21;
    private WebView web;
    private static final int REQ_MIC = 22;
    private ValueCallback<Uri[]> arquivoEscolhido;
    private PermissionRequest pedidoMic;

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
            // Microfone para o ditado por voz
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                boolean audio = false;
                for (String r : request.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) audio = true;
                if (!audio) { request.deny(); return; }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    pedidoMic = request;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                }
            }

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
        s.setTextZoom(getSharedPreferences("app", MODE_PRIVATE).getInt("fonte", 100));
        s.setUserAgentString(s.getUserAgentString() + " PlannerApp");
        Ponte ponte = new Ponte(this, null);
        ponte.aoFonte = pct -> runOnUiThread(() -> web.getSettings().setTextZoom(pct));
        web.addJavascriptInterface(ponte, "PlannerAndroid");

        // Permissão para notificações (Android 13+) e agenda dos avisos
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 23);
        Avisos.criarCanal(this);
        Avisos.reagendar(this);

        String aba = getIntent().getStringExtra("aba");
        if (estado != null) web.restoreState(estado);
        else web.loadUrl(aba != null ? SITE + "#" + aba : SITE);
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
    public void onRequestPermissionsResult(int pedido, String[] permissoes, int[] resultados) {
        if (pedido == REQ_MIC && pedidoMic != null) {
            if (resultados.length > 0 && resultados[0] == PackageManager.PERMISSION_GRANTED)
                pedidoMic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else pedidoMic.deny();
            pedidoMic = null;
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String aba = i.getStringExtra("aba");
        if (aba != null && web != null) web.evaluateJavascript("location.hash='" + aba.replaceAll("[^a-z-]", "") + "'", null);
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
