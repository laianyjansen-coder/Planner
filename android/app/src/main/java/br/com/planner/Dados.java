package br.com.planner;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Guarda o resumo do dia (vindo do site) e os checks feitos no widget que ainda não subiram. */
final class Dados {
    private static final String P = "widget";
    private Dados() { }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences(P, Context.MODE_PRIVATE); }

    static synchronized JSONObject resumo(Context c) {
        try { String s = sp(c).getString("resumo", null); return s == null ? null : new JSONObject(s); }
        catch (Exception e) { return null; }
    }

    static synchronized void salvarResumo(Context c, String json) { sp(c).edit().putString("resumo", json).apply(); }

    /** Marca/desmarca no resumo guardado (para o widget mudar na hora) e anota para mandar ao Firebase. */
    static synchronized void marcar(Context c, String k, String id, boolean f) {
        try {
            JSONObject r = resumo(c);
            if (r != null) {
                int feitos = r.optInt("feitos");
                for (String lista : new String[]{"foco", "dpu"}) {
                    JSONArray a = r.optJSONArray(lista);
                    if (a == null) continue;
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        if (k.equals(o.optString("k")) && id.equals(o.optString("id")) && o.optBoolean("f") != f) {
                            o.put("f", f);
                            if (lista.equals("foco")) feitos += f ? 1 : -1;
                        }
                    }
                }
                r.put("feitos", Math.max(0, Math.min(feitos, r.optInt("total"))));
                salvarResumo(c, r.toString());
            }
            anotar(c, k, id, f);
        } catch (Exception ignorado) { }
    }

    /** "Cumpri hoje" do widget de hábitos. */
    static synchronized void marcarHabito(Context c, String id, boolean f) {
        try {
            JSONObject r = resumo(c);
            JSONObject cr = r == null ? null : (r.optJSONObject("hab") == null ? null : r.optJSONObject("hab").optJSONObject("cr"));
            if (cr != null && id.equals(cr.optString("id")) && cr.optBoolean("dn") != f) {
                int feitos = Math.max(0, cr.optInt("f") + (f ? 1 : -1)), meta = Math.max(1, cr.optInt("m"));
                cr.put("dn", f);
                cr.put("f", feitos);
                cr.put("pct", Math.min(100, Math.round(feitos * 100f / meta)));
                cr.put("sub", feitos + " de " + meta + " · " + (f ? "cumprido hoje" : "hoje ainda não"));
                salvarResumo(c, r.toString());
            }
            anotar(c, "hab", id, f);
        } catch (Exception ignorado) { }
    }

    /** "Falhei hoje" (recaída) ou "Cumpri hoje" (sem recaída) de um hábito a abandonar. */
    static synchronized void marcarAbandono(Context c, String id, boolean falhei) {
        try {
            JSONObject r = resumo(c);
            JSONObject hab = r == null ? null : r.optJSONObject("hab");
            JSONArray a = hab == null ? null : hab.optJSONArray("ab");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!id.equals(o.optString("id")) || o.optBoolean("rel") == falhei) continue;
                if (falhei) { o.put("n0", o.optInt("n")); o.put("n", 0); }
                else if (o.has("n0")) o.put("n", o.optInt("n0"));
                o.put("rel", falhei);
            }
            if (r != null) salvarResumo(c, r.toString());
            anotar(c, "ab", id, falhei);
        } catch (Exception ignorado) { }
    }

    static synchronized boolean aberto(Context c, String id) { return sp(c).getStringSet("abertos", java.util.Collections.emptySet()).contains(id); }

    static synchronized void alternarAberto(Context c, String id) {
        java.util.Set<String> s = new java.util.HashSet<>(sp(c).getStringSet("abertos", java.util.Collections.emptySet()));
        if (!s.remove(id)) s.add(id);
        sp(c).edit().putStringSet("abertos", s).apply();
    }

    private static void anotar(Context c, String k, String id, boolean f) throws Exception {
        JSONArray p = new JSONArray(sp(c).getString("pendentes", "[]"));
        JSONArray n = new JSONArray();
        for (int i = 0; i < p.length(); i++) {
            JSONObject o = p.getJSONObject(i);
            if (!(k.equals(o.optString("k")) && id.equals(o.optString("id")))) n.put(o);
        }
        JSONObject novo = new JSONObject();
        novo.put("k", k); novo.put("id", id); novo.put("f", f); novo.put("em", System.currentTimeMillis());
        n.put(novo);
        sp(c).edit().putString("pendentes", n.toString()).apply();
    }

    static synchronized String tirarPendentes(Context c) {
        String s = sp(c).getString("pendentes", "[]");
        sp(c).edit().putString("pendentes", "[]").apply();
        return s;
    }
}
