package com.tony3974.temppng

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.concurrent.TimeUnit

/** How long a photo is kept. */
enum class Lifetime(val millis: Long, val chip: String, val label: String) {
    Hour1(TimeUnit.HOURS.toMillis(1), "1h", "1 hour"),
    Hours6(TimeUnit.HOURS.toMillis(6), "6h", "6 hours"),
    Hours12(TimeUnit.HOURS.toMillis(12), "12h", "12 hours"),
    Day1(TimeUnit.DAYS.toMillis(1), "1d", "1 day"),
    Days2(TimeUnit.DAYS.toMillis(2), "2d", "2 days"),
    Days3(TimeUnit.DAYS.toMillis(3), "3d", "3 days"),
    Days5(TimeUnit.DAYS.toMillis(5), "5d", "5 days"),
    Days7(TimeUnit.DAYS.toMillis(7), "7d", "7 days"),
    Days14(TimeUnit.DAYS.toMillis(14), "14d", "14 days"),
    Days30(TimeUnit.DAYS.toMillis(30), "30d", "30 days"),
}

enum class Flash { Off, Auto, On }

enum class Filter(val label: String) {
    None("Off"),
    BlackAndWhite("Black and white"),
    Sepia("Sepia"),
}

enum class SelfTimer(val seconds: Int) { Off(0), Three(3), Ten(10) }

/** The shape of a photo, held upright. */
enum class Ratio(val label: String, val widthOverHeight: Float) {
    FourThree("4:3", 3f / 4f),
    SixteenNine("16:9", 9f / 16f),
    Square("1:1", 1f),
}

data class AppSettings(
    val lifetime: Lifetime = Lifetime.Day1,
    // Camera screen
    val frontCamera: Boolean = false,
    val flash: Flash = Flash.Off,
    val filter: Filter = Filter.None,
    val timer: SelfTimer = SelfTimer.Off,
    val grid: Boolean = false,
    val ratio: Ratio = Ratio.FourThree,
    // Camera settings
    val highQuality: Boolean = false,
    val watermark: Boolean = false,
    val shutterSound: Boolean = false,
    val saveLocation: Boolean = false,
    val blurDetection: Boolean = true,
    val blurBadges: Boolean = true,
    // General settings
    val notifyExpiry: Boolean = false,
    val cleanupOnStartup: Boolean = true,
    val deleteSavedCopies: Boolean = false,
    val allowSave: Boolean = true,
    val dynamicColor: Boolean = false,
)

class SettingsStore(private val prefs: SharedPreferences) {
    constructor(context: Context) :
        this(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

    fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            lifetime = choice("lifetime", d.lifetime),
            frontCamera = prefs.getBoolean("frontCamera", d.frontCamera),
            flash = choice("flash", d.flash),
            filter = choice("filter", d.filter),
            timer = choice("timer", d.timer),
            grid = prefs.getBoolean("grid", d.grid),
            ratio = choice("ratio", d.ratio),
            highQuality = prefs.getBoolean("highQuality", d.highQuality),
            watermark = prefs.getBoolean("watermark", d.watermark),
            shutterSound = prefs.getBoolean("shutterSound", d.shutterSound),
            saveLocation = prefs.getBoolean("saveLocation", d.saveLocation),
            blurDetection = prefs.getBoolean("blurDetection", d.blurDetection),
            blurBadges = prefs.getBoolean("blurBadges", d.blurBadges),
            notifyExpiry = prefs.getBoolean("notifyExpiry", d.notifyExpiry),
            cleanupOnStartup = prefs.getBoolean("cleanupOnStartup", d.cleanupOnStartup),
            deleteSavedCopies = prefs.getBoolean("deleteSavedCopies", d.deleteSavedCopies),
            allowSave = prefs.getBoolean("allowSave", d.allowSave),
            dynamicColor = prefs.getBoolean("dynamicColor", d.dynamicColor),
        )
    }

    fun save(s: AppSettings) = prefs.edit {
        putString("lifetime", s.lifetime.name)
        putBoolean("frontCamera", s.frontCamera)
        putString("flash", s.flash.name)
        putString("filter", s.filter.name)
        putString("timer", s.timer.name)
        putBoolean("grid", s.grid)
        putString("ratio", s.ratio.name)
        putBoolean("highQuality", s.highQuality)
        putBoolean("watermark", s.watermark)
        putBoolean("shutterSound", s.shutterSound)
        putBoolean("saveLocation", s.saveLocation)
        putBoolean("blurDetection", s.blurDetection)
        putBoolean("blurBadges", s.blurBadges)
        putBoolean("notifyExpiry", s.notifyExpiry)
        putBoolean("cleanupOnStartup", s.cleanupOnStartup)
        putBoolean("deleteSavedCopies", s.deleteSavedCopies)
        putBoolean("allowSave", s.allowSave)
        putBoolean("dynamicColor", s.dynamicColor)
    }

    private inline fun <reified T : Enum<T>> choice(key: String, fallback: T): T {
        val name = prefs.getString(key, null)
        return enumValues<T>().firstOrNull { it.name == name } ?: fallback
    }
}
