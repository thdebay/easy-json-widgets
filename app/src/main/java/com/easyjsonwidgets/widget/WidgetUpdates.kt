package com.easyjsonwidgets.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.easyjsonwidgets.data.FetchResult
import com.easyjsonwidgets.data.JsonFetcher
import com.easyjsonwidgets.data.WidgetConfig
import com.easyjsonwidgets.data.configStore
import com.easyjsonwidgets.data.hasLocalNetworkAccess
import com.easyjsonwidgets.data.valueCacheStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Actualisation des widgets : toutes les 15 minutes (le minimum qu'Android
 * accorde à une tâche périodique), au toucher d'un widget, et chaque fois que
 * l'app interroge une source.
 */
object WidgetUpdates {
    private const val PERIODIC_WORK = "widgets-periodic"
    private const val NOW_WORK = "widgets-now"

    private val refreshingSources = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Sources en cours d'actualisation, signalées sur les widgets. Gardées en
     * mémoire seulement : si le processus s'arrête, rien ne reste bloqué.
     */
    val refreshing: StateFlow<Set<String>> = refreshingSources.asStateFlow()

    /** Redessine tous les widgets d'après la configuration et les dernières valeurs. */
    suspend fun redraw(context: Context) = ValueWidget().updateAll(context)

    /** Enregistre le résultat d'une requête de l'app, pour que les widgets en profitent. */
    suspend fun record(context: Context, sourceId: String, result: FetchResult) {
        val config = context.configStore.data.first()
        context.valueCacheStore.updateData { cache ->
            cache.withResult(sourceId, config.valuesOf(sourceId), result)
                .retainSources(config.sources.mapTo(mutableSetOf()) { it.id })
        }
        redraw(context)
    }

    /** Interroge les sources affichées par des widgets, sauf celles déjà en cours. */
    suspend fun refresh(context: Context) {
        val config = context.configStore.data.first()
        val sources = config.widgetSources().filter { it.id !in refreshingSources.value }
        if (sources.isEmpty()) return
        val ids = sources.mapTo(mutableSetOf()) { it.id }
        refreshingSources.update { it + ids }
        try {
            redraw(context)
            val localNetworkAllowed = context.hasLocalNetworkAccess()
            coroutineScope {
                sources.forEach { source ->
                    launch {
                        val result = JsonFetcher.fetch(source.url, source.headers, localNetworkAllowed)
                        context.valueCacheStore.updateData { it.withResult(source.id, config.valuesOf(source.id), result) }
                    }
                }
            }
        } finally {
            refreshingSources.update { it - ids }
            withContext(NonCancellable) { redraw(context) }
        }
    }

    /** Associe une valeur à un widget posé, l'affiche et lance l'actualisation. */
    suspend fun configure(context: Context, appWidgetId: Int, valueId: String) {
        context.configStore.updateData { it.withWidget(WidgetConfig(appWidgetId, listOf(valueId))) }
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        ValueWidget().update(context, glanceId)
        schedule(context)
        refreshSoon(context)
    }

    /** Planifie l'actualisation périodique ; sans effet si elle l'est déjà. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
            // Sans réseau, inutile d'essayer : l'heure affichée montre l'âge de la valeur.
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
    }

    /** Actualisation ponctuelle, dès que possible. */
    fun refreshSoon(context: Context) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork(NOW_WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().build())
    }
}

class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdates.refresh(applicationContext)
        return Result.success()
    }
}

/**
 * Toucher un widget l'actualise. La requête est faite sur-le-champ plutôt que
 * confiée à WorkManager, qui peut la différer : le toucher doit avoir un effet
 * visible. Elle dure 10 s au plus par source, bien en deçà de la minute dont
 * dispose ce rappel.
 */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        withTimeoutOrNull(45_000) { WidgetUpdates.refresh(context) }
    }
}
