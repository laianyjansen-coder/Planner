package br.com.planner;

import android.content.Context;
import android.webkit.JavascriptInterface;

/** Ligação entre o site (JavaScript) e o widget. */
final class Ponte {
    interface Pronto { void pronto(); }
    private final Context ctx;
    private final Pronto aoTerminar;

    Ponte(Context c, Pronto aoTerminar) { this.ctx = c.getApplicationContext(); this.aoTerminar = aoTerminar; }

    @JavascriptInterface
    public void salvar(String json) {
        Dados.salvarResumo(ctx, json);
        HojeWidget.atualizarTodos(ctx);
        HabitosWidget.atualizarTodos(ctx);
        Avisos.reagendar(ctx);
    }

    @JavascriptInterface
    public String pendentes() { return Dados.tirarPendentes(ctx); }

    @JavascriptInterface
    public void pronto() { if (aoTerminar != null) aoTerminar.pronto(); }
}
