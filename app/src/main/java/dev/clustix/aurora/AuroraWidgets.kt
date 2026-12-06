package dev.clustix.aurora

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.os.Build
import android.view.View
import androidx.compose.ui.graphics.toArgb
import dev.clustix.aurora.data.Preferences
import dev.clustix.aurora.data.TunnelStatus
import dev.clustix.aurora.data.UsageStatistics
import dev.clustix.aurora.data.effectiveCostume
import dev.clustix.aurora.ui.costumeSprite
import dev.clustix.aurora.ui.totalData
import dev.clustix.aurora.ui.usageTime
import dev.clustix.aurora.ui.ruCount
import dev.clustix.aurora.ui.auroraAccents
import dev.clustix.aurora.ui.blinkFrames

class AuroraSmallWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { val pending = goAsync(); AuroraWidgets.refresh(context) { pending.finish() } }
}
class AuroraStatusWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { val pending = goAsync(); AuroraWidgets.refresh(context) { pending.finish() } }
}
class AuroraStatsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { val pending = goAsync(); AuroraWidgets.refresh(context) { pending.finish() } }
}

object AuroraWidgets {
    private val backgrounds = mapOf("mint" to R.drawable.widget_bg_mint, "lilac" to R.drawable.widget_bg_lilac, "sky" to R.drawable.widget_bg_sky, "rose" to R.drawable.widget_bg_rose, "amber" to R.drawable.widget_bg_amber, "silver" to R.drawable.widget_bg_silver, "sakura" to R.drawable.widget_bg_sakura, "cyberpunk" to R.drawable.widget_bg_cyberpunk, "midnight" to R.drawable.widget_bg_midnight, "lavender" to R.drawable.widget_bg_lavender, "ocean" to R.drawable.widget_bg_ocean, "sunset" to R.drawable.widget_bg_sunset, "system" to R.drawable.widget_bg_system)
    internal fun backgroundFor(accent: String) = backgrounds[accent] ?: R.drawable.widget_bg_mint
    fun refresh(context: Context, complete: () -> Unit) { (context.applicationContext as AuroraApp).refreshWidgets(complete) }
    fun render(context: Context, prefs: Preferences, stats: UsageStatistics, status: TunnelStatus) {
        val manager = AppWidgetManager.getInstance(context)
        val text = when(status) { TunnelStatus.Connected -> "VPN подключён"; TunnelStatus.Connecting -> "Подключение…"; TunnelStatus.Disconnecting -> "Отключение…"; TunnelStatus.Error -> "Ошибка"; else -> "VPN отключён" }
        val pose = when(status) { TunnelStatus.Connected -> R.drawable.mascot_awake; TunnelStatus.Error -> R.drawable.mascot_detective; TunnelStatus.Connecting -> R.drawable.mascot_guide; else -> R.drawable.mascot_sleep }
        val pending = PendingIntent.getActivity(context, 994, Intent(context, WidgetToggleActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val accent = if (prefs.accent == "system") { if (Build.VERSION.SDK_INT >= 31) context.getColor(android.R.color.system_accent1_200) else 0xFFE0E0E0.toInt() } else (auroraAccents.firstOrNull { it.id == prefs.accent } ?: auroraAccents.first()).color.toArgb()
        listOf(Triple(AuroraSmallWidget::class.java, R.layout.widget_small, pose), Triple(AuroraStatusWidget::class.java, R.layout.widget_status, pose), Triple(AuroraStatsWidget::class.java, R.layout.widget_stats, if (status == TunnelStatus.Connected) R.drawable.mascot_trophy else pose)).forEach { (provider, layout, sprite) ->
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            if (ids.isEmpty()) return@forEach
            val views = RemoteViews(context.packageName, layout)
            val chosen = costumeSprite(effectiveCostume(prefs.costume), sprite)
            val frames = blinkFrames(chosen).takeIf { status == TunnelStatus.Connected }
            views.setInt(R.id.widget_root, "setBackgroundResource", backgroundFor(prefs.accent))
            views.setImageViewResource(R.id.widget_mascot, chosen)
            views.removeAllViews(R.id.widget_blink)
            if (frames != null) {
                repeat(19) { index ->
                    val frame = RemoteViews(context.packageName, R.layout.widget_blink_frame)
                    frame.setImageViewResource(R.id.widget_frame_image, if (index == 18) frames.closed else frames.open)
                    views.addView(R.id.widget_blink, frame)
                }
                views.setDisplayedChild(R.id.widget_blink, 0)
            }
            views.setViewVisibility(R.id.widget_mascot, if (frames == null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_blink, if (frames != null) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_status, text)
            views.setTextColor(R.id.widget_status, accent)
            if (layout != R.layout.widget_small) views.setTextColor(R.id.widget_title, accent)
            if (layout == R.layout.widget_stats) views.setTextViewText(R.id.widget_details, "${totalData(stats.totalBytes)}\n${usageTime(stats.connectedMs)} · ${ruCount(stats.sessions, "подключение", "подключения", "подключений")}")
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(ids, views)
        }
    }
}
