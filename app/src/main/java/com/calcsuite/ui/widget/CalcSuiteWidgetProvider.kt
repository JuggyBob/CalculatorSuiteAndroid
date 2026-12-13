package com.calcsuite.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.calcsuite.MainActivity
import com.calcsuite.R
import com.calcsuite.data.HistoryRepository
import com.calcsuite.data.Settings
import com.calcsuite.data.SettingsRepository
import com.calcsuite.data.ToolRegistry
import com.calcsuite.data.WIDGET_TOOL_CALCULATOR_ID
import com.calcsuite.ui.i18n.toolTitleResId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Home-screen widget: the last calculation plus three quick-open buttons and
 * a pencil shortcut to the widget settings (Appearance). Button targets come
 * from the widget settings (defaults: Calculator, Tip, Currency); tool
 * buttons deep-link to the tool route (calcsuite://tool/<toolId>).
 * Refreshed on history writes and settings changes via [refresh].
 */
class CalcSuiteWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val pending = goAsync()
            scope.launch {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, CalcSuiteWidgetProvider::class.java))
                for (id in ids) updateOne(context, manager, id)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.calcsuite.widget.REFRESH"
        private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        /** Asks every placed widget to re-read history and the widget settings. */
        fun refresh(context: Context) {
            context.sendBroadcast(
                Intent(ACTION_REFRESH).setPackage(context.packageName),
            )
        }

        private fun toolIntent(context: Context, toolId: String, requestCode: Int): PendingIntent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("calcsuite://tool/$toolId"))
                .setPackage(context.packageName)
            return PendingIntent.getActivity(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        fun updateOne(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val appContext = context.applicationContext
            val views = RemoteViews(appContext.packageName, R.layout.widget_calcsuite)
            scope.launch {
                val buttons = withTimeoutOrNull(3000) {
                    SettingsRepository(appContext).settings.first().widgetButtons
                } ?: Settings.DEFAULT.widgetButtons
                val lastText = withTimeoutOrNull(3000) {
                    val entries = HistoryRepository(appContext).history.first()
                    entries.firstOrNull()?.let { entry ->
                        val line = "${entry.input} = ${entry.result}"
                        if (line.length > 72) line.take(72) + "\u2026" else line
                    }
                } ?: appContext.getString(R.string.widget_last_empty)

                val buttonIds = listOf(
                    R.id.widget_btn_calculator,
                    R.id.widget_btn_tip,
                    R.id.widget_btn_currency,
                )
                buttons.forEachIndexed { index, toolId ->
                    val viewId = buttonIds[index]
                    if (toolId == WIDGET_TOOL_CALCULATOR_ID) {
                        views.setTextViewText(
                            viewId,
                            appContext.getString(R.string.widget_btn_calculator),
                        )
                        val calculatorIntent = Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        views.setOnClickPendingIntent(
                            viewId,
                            PendingIntent.getActivity(
                                appContext, index, calculatorIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            ),
                        )
                    } else {
                        views.setTextViewText(
                            viewId,
                            toolTitleResId(toolId)?.let { appContext.getString(it) }
                                ?: ToolRegistry.byId(toolId)?.title
                                ?: toolId,
                        )
                        views.setOnClickPendingIntent(
                            viewId,
                            toolIntent(appContext, toolId, index + 1),
                        )
                    }
                }

                val editIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("calcsuite://settings/appearance"),
                ).setPackage(appContext.packageName)
                views.setOnClickPendingIntent(
                    R.id.widget_btn_edit,
                    PendingIntent.getActivity(
                        appContext, 10, editIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )

                views.setTextViewText(R.id.widget_last, lastText)
                manager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}