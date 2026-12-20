package br.com.planner;

import android.appwidget.AppWidgetManager;
import android.content.Context;

/** Versão compacta do widget Hoje, para a tela de bloqueio (LockStar): topo, barra e as 3 próximas. */
public class HojeMiniWidget extends HojeWidget {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, montar(c, true));
        SyncJob.agendar(c, true);
    }

    @Override
    public void onDisabled(Context c) { }
}
