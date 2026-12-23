package com.jarvis.assistant

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews

// Widget da tela inicial: um toque liga ou desliga a Etit.
class EtitWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views(context))
    }

    companion object {
        fun views(ctx: Context): RemoteViews {
            val on = ListenService.instance?.isOn ?: false
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            v.setTextViewText(R.id.label, if (on) "●  ETIT LIGADA" else "○  ETIT DESLIGADA")
            v.setTextColor(R.id.label, Color.parseColor(if (on) "#00E676" else "#FF5252"))
            val fl = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val i = Intent(ctx, ListenService::class.java).setAction("TOGGLE")
            val pi = if (Build.VERSION.SDK_INT >= 26) {
                PendingIntent.getForegroundService(ctx, 2, i, fl)
            } else {
                PendingIntent.getService(ctx, 2, i, fl)
            }
            v.setOnClickPendingIntent(R.id.root, pi)
            return v
        }

        fun refresh(ctx: Context) {
            try {
                val m = AppWidgetManager.getInstance(ctx)
                val ids = m.getAppWidgetIds(ComponentName(ctx, EtitWidget::class.java))
                if (ids.isNotEmpty()) m.updateAppWidget(ids, views(ctx))
            } catch (e: Exception) {
            }
        }
    }
}
