package br.com.planner;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Widget "Hábitos": hábito a criar com anel e "Cumpri hoje", e os hábitos a abandonar com os dias sem. */
public class HabitosWidget extends AppWidgetProvider {
    static final String CUMPRI = "br.com.planner.CUMPRI";
    static final String ABRIR_AB = "br.com.planner.ABRIR_AB";
    static final String FALHEI = "br.com.planner.FALHEI";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, montar(c));
        SyncJob.agendar(c, true);
    }

    @Override
    public void onEnabled(Context c) { SyncJob.agendar(c, true); }

    @Override
    public void onDisabled(Context c) {
        if (AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, HojeWidget.class)).length == 0) SyncJob.cancelar(c);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (CUMPRI.equals(i.getAction())) {
            String id = i.getStringExtra("id");
            if (id != null) {
                Dados.marcarHabito(c, id, i.getBooleanExtra("f", true));
                atualizarTodos(c);
                SyncJob.agendar(c, true);
            }
            return;
        }
        if (ABRIR_AB.equals(i.getAction())) {
            String id = i.getStringExtra("id");
            if (id != null) { Dados.alternarAberto(c, id); atualizarTodos(c); }
            return;
        }
        if (FALHEI.equals(i.getAction())) {
            String id = i.getStringExtra("id");
            if (id != null) {
                Dados.marcarAbandono(c, id, i.getBooleanExtra("f", true));
                atualizarTodos(c);
                SyncJob.agendar(c, true);
            }
            return;
        }
        super.onReceive(c, i);
    }

    static void atualizarTodos(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, HabitosWidget.class));
        if (ids.length == 0) return;
        RemoteViews v = montar(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    private static PendingIntent transmitir(Context c, String acao, String id, boolean f, String tipo) {
        Intent t = new Intent(c, HabitosWidget.class).setAction(acao)
                .setData(Uri.parse("planner://" + tipo + "/" + Uri.encode(id)))
                .putExtra("id", id).putExtra("f", f);
        return PendingIntent.getBroadcast(c, (tipo + id).hashCode(), t, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static RemoteViews montar(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_habitos);
        Intent ab = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("aba", "metas");
        PendingIntent abrir = PendingIntent.getActivity(c, 1, ab, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.h_root, abrir);

        JSONObject r = Dados.resumo(c);
        JSONObject hab = r == null ? null : r.optJSONObject("hab");
        if (hab == null) {
            v.setViewVisibility(R.id.h_cr, View.GONE);
            v.setViewVisibility(R.id.h_semcr, View.VISIBLE);
            v.setTextViewText(R.id.h_semcr, "Abra o Planner uma vez para carregar os seus hábitos.");
            return v;
        }
        String hoje = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        v.setTextViewText(R.id.h_data, hoje.equals(r.optString("dia")) ? r.optString("data") : "ATUALIZANDO…");

        JSONObject cr = hab.optJSONObject("cr");
        if (cr == null) {
            v.setViewVisibility(R.id.h_cr, View.GONE);
            v.setViewVisibility(R.id.h_semcr, View.VISIBLE);
        } else {
            v.setViewVisibility(R.id.h_cr, View.VISIBLE);
            v.setViewVisibility(R.id.h_semcr, View.GONE);
            int pct = cr.optInt("pct");
            v.setProgressBar(R.id.h_anel, 100, pct, false);
            v.setTextViewText(R.id.h_pct, pct + "%");
            v.setTextViewText(R.id.h_nome, cr.optString("nome"));
            v.setTextViewText(R.id.h_sub, cr.optString("sub"));
            boolean dn = cr.optBoolean("dn"), pode = cr.optBoolean("pode");
            if (!pode) {
                v.setViewVisibility(R.id.h_btn, View.GONE);
            } else {
                v.setViewVisibility(R.id.h_btn, View.VISIBLE);
                v.setTextViewText(R.id.h_btn, dn ? "✓ Cumpri hoje" : "Cumpri hoje");
                v.setInt(R.id.h_btn, "setBackgroundResource", dn ? R.drawable.w_btn_ok : R.drawable.w_btn);
                v.setTextColor(R.id.h_btn, c.getColor(dn ? R.color.w_title : R.color.w_btnink));
                String id = cr.optString("id");
                Intent t = new Intent(c, HabitosWidget.class).setAction(CUMPRI)
                        .setData(Uri.parse("planner://cumpri/" + Uri.encode(id)))
                        .putExtra("id", id).putExtra("f", !dn);
                v.setOnClickPendingIntent(R.id.h_btn, PendingIntent.getBroadcast(c, ("h" + id).hashCode(), t,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
        }

        v.removeAllViews(R.id.h_lista);
        JSONArray a = hab.optJSONArray("ab");
        if (a != null && a.length() > 0) {
            RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.w_sec);
            s.setTextViewText(R.id.w_sec, "Abandonar");
            v.addView(R.id.h_lista, s);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                RemoteViews it = new RemoteViews(c.getPackageName(), R.layout.w_ab);
                int n = o.optInt("n");
                it.setTextViewText(R.id.a_n, String.valueOf(n));
                it.setTextViewText(R.id.a_dias, n == 1 ? "dia sem" : "dias sem");
                it.setTextViewText(R.id.a_nome, o.optString("nome"));
                boolean rel = o.optBoolean("rel");
                it.setTextViewText(R.id.a_sub, rel ? "falhou hoje · o contador recomeça amanhã" : o.optString("sub"));
                String id = o.optString("id");
                it.setOnClickPendingIntent(R.id.a_row, transmitir(c, ABRIR_AB, id, true, "x"));
                boolean aberto = Dados.aberto(c, id);
                it.setImageViewResource(R.id.a_seta, aberto ? R.drawable.w_seta_up : R.drawable.w_seta);
                it.setViewVisibility(R.id.a_abre, aberto ? View.VISIBLE : View.GONE);
                if (aberto) {
                    it.setTextViewText(R.id.a_ok, rel ? "Cumpri hoje" : "✓ Cumpri hoje");
                    it.setTextViewText(R.id.a_fal, rel ? "✓ Falhei hoje" : "Falhei hoje");
                    it.setInt(R.id.a_ok, "setBackgroundResource", rel ? R.drawable.w_btn_ok : R.drawable.w_btn);
                    it.setTextColor(R.id.a_ok, c.getColor(rel ? R.color.w_title : R.color.w_btnink));
                    it.setInt(R.id.a_fal, "setBackgroundResource", rel ? R.drawable.w_btn : R.drawable.w_btn_ok);
                    it.setTextColor(R.id.a_fal, c.getColor(rel ? R.color.w_btnink : R.color.w_title));
                    it.setOnClickPendingIntent(R.id.a_ok, transmitir(c, FALHEI, id, false, "ok"));
                    it.setOnClickPendingIntent(R.id.a_fal, transmitir(c, FALHEI, id, true, "fal"));
                }
                v.addView(R.id.h_lista, it);
            }
        }
        return v;
    }
}
