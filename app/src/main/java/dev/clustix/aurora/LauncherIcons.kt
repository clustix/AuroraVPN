package dev.clustix.aurora

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object LauncherIcons {
    data class Choice(val id: String, val title: String, val preview: Int, val alias: String)
    val choices = listOf(
        Choice("classic", "Сияние", R.drawable.aurora_avatar, "LauncherClassic"),
        Choice("starlight", "Звёзды", R.drawable.icon_starlight, "LauncherStarlight"),
        Choice("cozy", "Уют", R.drawable.icon_cozy, "LauncherCozy"),
        Choice("guide", "Проводник", R.drawable.icon_guide, "LauncherGuide"),
        Choice("detective", "Детектив", R.drawable.icon_detective, "LauncherDetective"),
        Choice("cyber", "Кибер-курьер", R.drawable.icon_cyber, "LauncherCyber"),
        Choice("blossom", "Сакура", R.drawable.icon_blossom, "LauncherBlossom"),
        Choice("holiday", "Новогодняя", R.drawable.icon_holiday, "LauncherHoliday"),
        Choice("mono", "Монохром", R.drawable.icon_mono, "LauncherMono"),
        Choice("dawn", "Рассвет", R.drawable.icon_dawn, "LauncherDawn"),
        Choice("midnight", "Полночь", R.drawable.icon_midnight, "LauncherMidnight"),
        Choice("sunset", "Закат", R.drawable.icon_sunset, "LauncherSunset")
    )
    fun select(context: Context, id: String) {
        val selected = choices.firstOrNull { it.id == id } ?: return
        val pm = context.packageManager
        fun component(c: Choice) = ComponentName(context.packageName, "${context.packageName}.${c.alias}")
        pm.setComponentEnabledSetting(component(selected), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        choices.filterNot { it == selected }.forEach { pm.setComponentEnabledSetting(component(it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
    }
}
