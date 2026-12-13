package com.easyjsonwidgets.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Point d'entrée des widgets pour Android. */
class ValueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ValueWidget()

    /** Premier widget posé. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdates.schedule(context)
    }

    /** Widgets posés ou téléphone redémarré : l'actualisation reste planifiée. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetUpdates.schedule(context)
    }

    /** Dernier widget retiré : plus rien à actualiser. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdates.cancel(context)
    }
}

/**
 * Pose d'un widget depuis l'app : Android affiche sa propre confirmation, et
 * le lanceur ne montre pas alors l'écran de choix de la valeur. La valeur est
 * donc choisie avant, et associée au widget dès que celui-ci est posé.
 */
object WidgetPinning {
    private const val EXTRA_VALUE_ID = "valueId"

    fun isSupported(context: Context): Boolean = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    fun request(context: Context, valueId: String) {
        val callback = PendingIntent.getBroadcast(
            context,
            valueId.hashCode(),
            Intent(context, WidgetPinnedReceiver::class.java).putExtra(EXTRA_VALUE_ID, valueId),
            // Modifiable : Android y ajoute l'identifiant du widget posé.
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        AppWidgetManager.getInstance(context)
            .requestPinAppWidget(ComponentName(context, ValueWidgetReceiver::class.java), null, callback)
    }

    internal fun valueId(intent: Intent): String? = intent.getStringExtra(EXTRA_VALUE_ID)
}

/** Reçoit l'identifiant du widget que l'utilisateur vient de poser depuis l'app. */
class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val valueId = WidgetPinning.valueId(intent)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || valueId == null) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetUpdates.configure(context.applicationContext, appWidgetId, valueId)
            } finally {
                pending.finish()
            }
        }
    }
}
