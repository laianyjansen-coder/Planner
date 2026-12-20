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

    /** Tamanho da letra escolhido nas Configurações (em %). */
    @JavascriptInterface
    public void fonte(int pct) {
        int v = Math.max(70, Math.min(160, pct));
        ctx.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putInt("fonte", v).apply();
        if (aoFonte != null) aoFonte.fonte(v);
    }

    interface Fonte { void fonte(int pct); }
    Fonte aoFonte;

    @JavascriptInterface
    public void pronto() { if (aoTerminar != null) aoTerminar.pronto(); }
}
