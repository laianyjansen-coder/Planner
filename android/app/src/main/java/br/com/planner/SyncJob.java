package br.com.planner;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Abre o Planner escondido para mandar os checks do widget e trazer o dia atualizado. */
public class SyncJob extends JobService {
    static final int AGORA = 7101, PERIODICO = 7102;
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean fim;

    static void agendar(Context c, boolean agora) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        ComponentName cn = new ComponentName(c, SyncJob.class);
        if (agora) {
            js.schedule(new JobInfo.Builder(AGORA, cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setOverrideDeadline(60_000).build());
        }
        if (js.getPendingJob(PERIODICO) == null) {
            js.schedule(new JobInfo.Builder(PERIODICO, cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(30 * 60_000L).setPersisted(true).build());
        }
    }

    static void cancelar(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js != null) { js.cancel(AGORA); js.cancel(PERIODICO); }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        fim = false;
        h.post(() -> {
            try {
                web = new WebView(getApplicationContext());
                WebSettings s = web.getSettings();
                s.setJavaScriptEnabled(true);
                s.setDomStorageEnabled(true);
                s.setDatabaseEnabled(true);
                s.setUserAgentString(s.getUserAgentString() + " PlannerApp");
                web.setWebViewClient(new WebViewClient());
                web.addJavascriptInterface(new Ponte(this, () -> h.post(() -> terminar(params))), "PlannerAndroid");
                web.loadUrl(MainActivity.SITE);
            } catch (Exception e) { terminar(params); }
        });
        h.postDelayed(() -> terminar(params), 50_000);
        return true;
    }

    private void terminar(JobParameters params) {
        if (fim) return;
        fim = true;
        h.removeCallbacksAndMessages(null);
        if (web != null) { try { web.destroy(); } catch (Exception ignorado) { } web = null; }
        HojeWidget.atualizarTodos(this);
        HabitosWidget.atualizarTodos(this);
        jobFinished(params, false);
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        fim = true;
        h.removeCallbacksAndMessages(null);
        h.post(() -> { if (web != null) { web.destroy(); web = null; } });
        return false;
    }
}
