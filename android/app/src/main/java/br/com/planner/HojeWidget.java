package br.com.planner;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Widget "Hoje": topo com progresso, Foco de hoje (por prioridade), Agenda e Trabalho · DPU. */
public class HojeWidget extends AppWidgetProvider {
    static final String MARCAR = "br.com.planner.MARCAR";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, montar(c));
        SyncJob.agendar(c, true);
    }

    @Override
    public void onEnabled(Context c) { SyncJob.agendar(c, true); }

    @Override
    public void onDisabled(Context c) {
        if (AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, HabitosWidget.class)).length == 0) SyncJob.cancelar(c);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (MARCAR.equals(i.getAction())) {
            String k = i.getStringExtra("k"), id = i.getStringExtra("id");
            if (k != null && id != null) {
                Dados.marcar(c, k, id, i.getBooleanExtra("f", true));
                atualizarTodos(c);
                SyncJob.agendar(c, true);
            }
            return;
        }
        super.onReceive(c, i);
    }

    static void atualizarTodos(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, HojeWidget.class));
        if (ids.length > 0) { RemoteViews v = montar(c); for (int id : ids) m.updateAppWidget(id, v); }
        int[] mi = m.getAppWidgetIds(new ComponentName(c, HojeMiniWidget.class));
        if (mi.length > 0) { RemoteViews v = montar(c, true); for (int id : mi) m.updateAppWidget(id, v); }
    }

    private static int cor(String s, int padrao) {
        try { return Color.parseColor(s); } catch (Exception e) { return padrao; }
    }

    static RemoteViews montar(Context c) { return montar(c, false); }

    static RemoteViews montar(Context c, boolean mini) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_hoje);
        PendingIntent abrir = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.w_root, abrir);

        JSONObject r = Dados.resumo(c);
        if (r == null) return v;
        v.removeAllViews(R.id.w_lista);

        String hoje = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        boolean velho = !hoje.equals(r.optString("dia"));
        int total = r.optInt("total"), feitos = r.optInt("feitos");
        String data = r.optString("data");
        if (velho) data = "ATUALIZANDO…";
        else if (total > 0) data += " · " + feitos + " DE " + total;
        v.setTextViewText(R.id.w_data, data);
        v.setProgressBar(R.id.w_barra, 100, total > 0 ? Math.round(feitos * 100f / total) : 0, false);

        if (mini) {
            JSONArray fo = r.optJSONArray("foco");
            int n = 0;
            if (fo != null) for (int i = 0; i < fo.length() && n < 3; i++) {
                JSONObject o = fo.optJSONObject(i);
                if (o != null && !o.optBoolean("f")) { item(c, v, o, false, abrir); n++; }
            }
            JSONArray a0 = r.optJSONArray("ag");
            if (n < 3 && a0 != null && a0.length() > 0) {
                JSONObject o = a0.optJSONObject(0);
                RemoteViews a = new RemoteViews(c.getPackageName(), R.layout.w_ag);
                a.setTextViewText(R.id.w_atxt, o.optString("t"));
                a.setTextViewText(R.id.w_hora, o.optString("h"));
                a.setInt(R.id.w_dot, "setColorFilter", cor(o.optString("c"), 0xFF5A6E9A));
                a.setOnClickPendingIntent(R.id.w_ag, abrir);
                v.addView(R.id.w_lista, a);
                n++;
            }
            if (n == 0) vazio(c, v, total > 0 ? "Foco de hoje cumprido!" : "Nada marcado para hoje.");
            return v;
        }

        // Foco de hoje
        secao(c, v, "Foco de hoje");
        JSONArray foco = r.optJSONArray("foco");
        if (foco == null || foco.length() == 0) vazio(c, v, "Nada marcado para hoje.");
        else for (int i = 0; i < foco.length(); i++) item(c, v, foco.optJSONObject(i), false, abrir);
        int mais = r.optInt("mais");
        if (mais > 0) vazio(c, v, "Mais " + mais + " na fila.");

        // Agenda
        JSONArray ag = r.optJSONArray("ag");
        if (ag != null && ag.length() > 0) {
            secao(c, v, "Agenda");
            for (int i = 0; i < ag.length(); i++) {
                JSONObject o = ag.optJSONObject(i);
                RemoteViews a = new RemoteViews(c.getPackageName(), R.layout.w_ag);
                a.setTextViewText(R.id.w_atxt, o.optString("t"));
                a.setTextViewText(R.id.w_hora, o.optString("h"));
                a.setInt(R.id.w_dot, "setColorFilter", cor(o.optString("c"), 0xFF5A6E9A));
                a.setOnClickPendingIntent(R.id.w_ag, abrir);
                v.addView(R.id.w_lista, a);
            }
        }

        // Trabalho · DPU
        JSONArray dpu = r.optJSONArray("dpu");
        if (dpu != null && dpu.length() > 0) {
            secao(c, v, "Trabalho · DPU");
            for (int i = 0; i < dpu.length(); i++) item(c, v, dpu.optJSONObject(i), true, abrir);
        }
        return v;
    }

    private static void secao(Context c, RemoteViews v, String t) {
        RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.w_sec);
        s.setTextViewText(R.id.w_sec, t);
        v.addView(R.id.w_lista, s);
    }

    private static void vazio(Context c, RemoteViews v, String t) {
        RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.w_vazio);
        s.setTextViewText(R.id.w_vazio, t);
        v.addView(R.id.w_lista, s);
    }

    private static void item(Context c, RemoteViews v, JSONObject o, boolean dpu, PendingIntent abrir) {
        if (o == null) return;
        boolean f = o.optBoolean("f");
        RemoteViews it = new RemoteViews(c.getPackageName(), R.layout.w_item);
        it.setTextViewText(R.id.w_txt, o.optString("t"));
        it.setImageViewResource(R.id.w_ck, f ? R.drawable.w_ck_on : (dpu ? R.drawable.w_ck_dpu : R.drawable.w_ck_off));
        if (f) {
            it.setInt(R.id.w_txt, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG | Paint.ANTI_ALIAS_FLAG);
            it.setTextColor(R.id.w_txt, c.getColor(R.color.w_done));
        }
        if (dpu) {
            it.setTextViewText(R.id.w_lado, o.optString("s"));
            if (o.optBoolean("late")) it.setTextColor(R.id.w_lado, c.getColor(R.color.w_late));
        } else if (!f && o.has("tag")) {
            int cc = cor(o.optString("c"), 0xFFC28A4A);
            it.setTextViewText(R.id.w_pill, o.optString("tag"));
            it.setViewVisibility(R.id.w_pill, View.VISIBLE);
            if (Build.VERSION.SDK_INT >= 31) {
                it.setColorStateList(R.id.w_pill, "setBackgroundTintList", ColorStateList.valueOf(cc));
            } else {
                it.setInt(R.id.w_pill, "setBackgroundColor", 0);
                it.setTextColor(R.id.w_pill, cc);
            }
        }
        String k = o.optString("k"), id = o.optString("id");
        Intent marcar = new Intent(c, HojeWidget.class).setAction(MARCAR)
                .setData(Uri.parse("planner://marcar/" + Uri.encode(k) + "/" + Uri.encode(id)))
                .putExtra("k", k).putExtra("id", id).putExtra("f", !f);
        it.setOnClickPendingIntent(R.id.w_ck, PendingIntent.getBroadcast(c, (k + id).hashCode(), marcar,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        it.setOnClickPendingIntent(R.id.w_item, abrir);
        v.addView(R.id.w_lista, it);
    }
}
