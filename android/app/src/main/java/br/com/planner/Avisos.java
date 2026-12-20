package br.com.planner;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Notificações do Planner: agenda os alarmes a partir do resumo que o site manda e mostra os avisos. */
public class Avisos extends BroadcastReceiver {
    static final String CANAL = "planner_avisos";
    static final String DISPARO = "br.com.planner.AVISO";
    private static final String[] FIXOS = {"resumo", "habito", "checklist", "planejar"};

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (DISPARO.equals(a)) {
            String tipo = i.getStringExtra("tipo");
            if (tipo == null) mostrar(c, i.getStringExtra("ti"), i.getStringExtra("tx"), i.getStringExtra("aba"), i.getIntExtra("n", 1));
            else fixo(c, tipo);
        }
        reagendar(c);
    }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("avisos", Context.MODE_PRIVATE); }

    static void criarCanal(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CANAL, "Avisos do Planner", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Lembretes, remédios, prazos, resumo do dia e hábitos");
        nm.createNotificationChannel(ch);
    }

    static void mostrar(Context c, String ti, String tx, String aba, int n) {
        if (ti == null) return;
        criarCanal(c);
        Intent abrir = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (aba != null) abrir.putExtra("aba", aba);
        PendingIntent pi = PendingIntent.getActivity(c, 1000 + n, abrir.setData(Uri.parse("planner://aviso/" + n)),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_aviso)
                .setColor(0xFF4B2E52)
                .setContentTitle(ti)
                .setContentText(tx == null ? "" : tx)
                .setStyle(new Notification.BigTextStyle().bigText(tx == null ? "" : tx))
                .setContentIntent(pi)
                .setAutoCancel(true);
        try { c.getSystemService(NotificationManager.class).notify(n, b.build()); } catch (SecurityException semPermissao) { }
    }

    private static boolean hojeOk(JSONObject r) {
        String hoje = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return r != null && hoje.equals(r.optString("dia"));
    }

    /** Avisos de horário fixo: o conteúdo vem do resumo mais recente. */
    private static void fixo(Context c, String tipo) {
        JSONObject r = Dados.resumo(c);
        boolean ok = hojeOk(r);
        switch (tipo) {
            case "resumo": {
                if (!ok) { mostrar(c, "Bom dia!", "Abra o Planner para ver o seu dia.", null, 10); return; }
                StringBuilder s = new StringBuilder();
                JSONArray f = r.optJSONArray("foco");
                int pend = 0;
                if (f != null) for (int i = 0; i < f.length(); i++) if (!f.optJSONObject(i).optBoolean("f")) {
                    if (pend < 3) s.append("• ").append(f.optJSONObject(i).optString("t")).append(" (").append(f.optJSONObject(i).optString("tag")).append(")\n");
                    pend++;
                }
                JSONArray ag = r.optJSONArray("ag");
                if (ag != null) for (int i = 0; i < ag.length(); i++) {
                    JSONObject o = ag.optJSONObject(i);
                    s.append("• ").append(o.optString("h").isEmpty() ? "" : o.optString("h") + " ").append(o.optString("t")).append("\n");
                }
                JSONArray d = r.optJSONArray("dpu");
                int prazos = 0;
                if (d != null) for (int i = 0; i < d.length(); i++) if (!d.optJSONObject(i).optBoolean("f") && d.optJSONObject(i).optBoolean("late")) prazos++;
                if (prazos > 0) s.append("• ").append(prazos).append(prazos == 1 ? " prazo da DPU para hoje" : " prazos da DPU para hoje ou atrasados").append("\n");
                String t = s.length() == 0 ? "Nada marcado para hoje. Bom dia!" : s.toString().trim();
                mostrar(c, "Seu dia: " + pend + (pend == 1 ? " tarefa no foco" : " tarefas no foco"), t, "visao-geral", 10);
                return;
            }
            case "habito": {
                JSONObject h = ok && r.optJSONObject("hab") != null ? r.optJSONObject("hab").optJSONObject("cr") : null;
                if (h != null && h.optBoolean("pode") && !h.optBoolean("dn"))
                    mostrar(c, "Hábito do dia: " + h.optString("nome"), "Você ainda não marcou hoje. Já cumpriu?", "metas", 11);
                return;
            }
            case "checklist": {
                if (!ok) return;
                JSONArray f = r.optJSONArray("foco");
                int tot = r.optInt("total"), feitos = r.optInt("feitos");
                StringBuilder s = new StringBuilder();
                if (f != null) for (int i = 0; i < f.length(); i++) if (!f.optJSONObject(i).optBoolean("f"))
                    s.append("• ").append(f.optJSONObject(i).optString("t")).append("\n");
                JSONObject h = r.optJSONObject("hab") != null ? r.optJSONObject("hab").optJSONObject("cr") : null;
                if (h != null && h.optBoolean("pode") && !h.optBoolean("dn")) s.append("• Hábito: ").append(h.optString("nome")).append("\n");
                if (tot == 0 && s.length() == 0) return;
                String titulo = s.length() == 0 ? "Dia completo! " + feitos + " de " + tot + " feitos" : "Checklist do dia: " + feitos + " de " + tot + " feitos";
                mostrar(c, titulo, s.length() == 0 ? "Tudo do foco de hoje foi cumprido." : "Ainda falta:\n" + s.toString().trim(), "visao-geral", 12);
                return;
            }
            case "planejar": {
                if (r == null || r.optBoolean("planPend", true))
                    mostrar(c, "Hora de planejar a semana", "Defina as metas da próxima semana no Planner.", "metas", 13);
            }
        }
    }

    private static long proximo(int diaSemana, int h, int m) {
        Calendar k = Calendar.getInstance();
        k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        k.set(Calendar.HOUR_OF_DAY, h); k.set(Calendar.MINUTE, m);
        if (diaSemana > 0) { while (k.get(Calendar.DAY_OF_WEEK) != diaSemana || k.getTimeInMillis() <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_MONTH, 1); }
        else if (k.getTimeInMillis() <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_MONTH, 1);
        return k.getTimeInMillis();
    }

    private static void alarme(Context c, AlarmManager am, int cod, long quando, Intent i) {
        PendingIntent pi = PendingIntent.getBroadcast(c, cod, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        boolean exato = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        if (exato) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
    }

    /** Refaz todos os alarmes: os fixos e os do resumo (lembretes, remédios, prazos). */
    static synchronized void reagendar(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        Set<String> antes = sp(c).getStringSet("codigos", new HashSet<>());
        for (String cod : antes) {
            Intent i = new Intent(c, Avisos.class).setAction(DISPARO).setData(Uri.parse("planner://alarme/" + cod));
            PendingIntent pi = PendingIntent.getBroadcast(c, Integer.parseInt(cod), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE);
            if (pi != null) { am.cancel(pi); pi.cancel(); }
        }
        Set<String> agora = new HashSet<>();
        JSONObject r0 = Dados.resumo(c);
        JSONObject av = r0 == null ? null : r0.optJSONObject("av");
        String[] chave = {"res", "hab", "chk", "plan"};
        String[] padrao = {"06:00", "20:00", "21:00", "18:00"};
        for (int j = 0; j < FIXOS.length; j++) {
            JSONObject o = av == null ? null : av.optJSONObject(chave[j]);
            if (o != null && !o.optBoolean("on", true)) continue;
            String h = o == null ? padrao[j] : o.optString("h", padrao[j]);
            int hh, mm;
            try { hh = Integer.parseInt(h.substring(0, 2)); mm = Integer.parseInt(h.substring(3, 5)); }
            catch (Exception e) { hh = Integer.parseInt(padrao[j].substring(0, 2)); mm = 0; }
            int cod = 500 + j;
            Intent i = new Intent(c, Avisos.class).setAction(DISPARO).setData(Uri.parse("planner://alarme/" + cod)).putExtra("tipo", FIXOS[j]);
            alarme(c, am, cod, proximo(j == 3 ? Calendar.SUNDAY : 0, hh, mm), i);
            agora.add(String.valueOf(cod));
        }
        JSONObject r = Dados.resumo(c);
        JSONArray ev = r == null ? null : r.optJSONArray("ev");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
        long agoraMs = System.currentTimeMillis();
        if (ev != null) for (int j = 0; j < ev.length(); j++) {
            JSONObject o = ev.optJSONObject(j);
            if (o == null) continue;
            long quando;
            try { quando = f.parse(o.optString("t")).getTime(); } catch (Exception e) { continue; }
            if (quando <= agoraMs) continue;
            int cod = 600 + j;
            Intent i = new Intent(c, Avisos.class).setAction(DISPARO).setData(Uri.parse("planner://alarme/" + cod))
                    .putExtra("ti", o.optString("ti")).putExtra("tx", o.optString("tx")).putExtra("aba", o.optString("aba"))
                    .putExtra("n", 100 + (o.optString("t") + o.optString("ti")).hashCode() % 100000);
            alarme(c, am, cod, quando, i);
            agora.add(String.valueOf(cod));
        }
        sp(c).edit().putStringSet("codigos", agora).apply();
    }
}
