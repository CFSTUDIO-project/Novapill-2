package app.novapill.android.util

enum class WeatherKind { CLEAR_DAY, CLEAR_NIGHT, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER, UNKNOWN }

/** WMO weather interpretation codes as used by Open-Meteo. */
object WeatherCodes {
    fun kind(code: Int, isDay: Boolean): WeatherKind = when (code) {
        0 -> if (isDay) WeatherKind.CLEAR_DAY else WeatherKind.CLEAR_NIGHT
        1, 2 -> WeatherKind.PARTLY_CLOUDY
        3 -> WeatherKind.CLOUDY
        45, 48 -> WeatherKind.FOG
        51, 53, 55, 56, 57 -> WeatherKind.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherKind.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW
        95, 96, 99 -> WeatherKind.THUNDER
        else -> WeatherKind.UNKNOWN
    }

    fun label(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm, hail"
        else -> "Unknown"
    }

    /**
     * How hard it is falling: 0 none, 1 light, 2 moderate, 3 heavy, 4 violent. Uses the measured amount (mm in the last
     * hour, the usual meteorological bands: under 2.5 light, under 7.6 moderate, under 20 heavy) and the forecast code,
     * whichever says more, so a "heavy rain" code with a small reading still shows heavy rain and a downpour that the
     * code calls "rain" still shows a downpour.
     */
    fun intensity(code: Int, precipMm: Double): Int {
        val byCode = when (code) {
            51, 56, 61, 66, 80, 71, 85, 77 -> 1
            53, 63, 81, 73, 86 -> 2
            55, 57, 65, 67, 82, 75, 95 -> 3
            96, 99 -> 4
            else -> 0
        }
        val byAmount = when {
            precipMm.isNaN() || precipMm <= 0.0 -> 0
            precipMm < 2.5 -> 1
            precipMm < 7.6 -> 2
            precipMm < 20.0 -> 3
            else -> 4
        }
        return maxOf(byCode, byAmount)
    }

    /** True when the picture should show falling water or snow: any wet kind, or a measured amount above a trace. */
    fun isWet(kind: WeatherKind, precipMm: Double): Boolean = when (kind) {
        WeatherKind.DRIZZLE, WeatherKind.RAIN, WeatherKind.SNOW, WeatherKind.THUNDER -> true
        else -> !precipMm.isNaN() && precipMm >= 0.1
    }

    fun toFahrenheit(celsius: Double): Double = celsius * 9.0 / 5.0 + 32.0

    /** 27° (never "-0°"). */
    fun formatTemp(celsius: Double, fahrenheit: Boolean): String {
        val value = if (fahrenheit) toFahrenheit(celsius) else celsius
        val rounded = Math.round(value).toInt()
        return "$rounded°"
    }
}
