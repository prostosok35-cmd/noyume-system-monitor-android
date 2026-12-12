package com.noyume.systemmonitor.monitor

import java.util.Locale

/** Number formatting shared by the notification and the overlay. */
object Formats {

    /** Decimal string with a fixed number of digits after the point. */
    fun decimal(value: Double, digits: Int): String =
        String.format(Locale.US, "%.${digits}f", value)

    /** Megabits per second: two digits below 10, one digit above. */
    fun mbps(value: Double): String = decimal(value, if (value < 10.0) 2 else 1)
}
