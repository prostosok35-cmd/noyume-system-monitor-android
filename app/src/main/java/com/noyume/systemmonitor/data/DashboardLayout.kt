package com.noyume.systemmonitor.data

/** One card of the main screen and whether it is shown. */
data class DashboardCard(val id: String, val visible: Boolean)

/**
 * Order and visibility of the cards on the main screen.
 * Kept as one short string: "battery,cpu,-network". A minus sign hides the card.
 * One string keeps the settings store small and the value easy to read.
 */
object DashboardLayout {

    const val BATTERY = "battery"
    const val CPU = "cpu"
    const val NETWORK = "network"

    /** The same names are used for the lines of the floating window. */
    const val DEFAULT = "$BATTERY,$CPU,$NETWORK"

    private val known = listOf(BATTERY, CPU, NETWORK)

    fun parse(value: String): List<DashboardCard> {
        val parsed = value.split(",")
            .mapNotNull { token ->
                val trimmed = token.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val id = trimmed.removePrefix("-")
                if (id !in known) null else DashboardCard(id, !trimmed.startsWith("-"))
            }
            .distinctBy { it.id }

        // A card that is missing from the saved value appears at the end, shown.
        val missing = known.filter { id -> parsed.none { it.id == id } }
        return parsed + missing.map { DashboardCard(it, true) }
    }

    fun encode(cards: List<DashboardCard>): String =
        cards.joinToString(",") { (if (it.visible) "" else "-") + it.id }

    /** Moves one card up (by = -1) or down (by = 1). */
    fun move(cards: List<DashboardCard>, index: Int, by: Int): List<DashboardCard> {
        val target = index + by
        if (index !in cards.indices || target !in cards.indices) return cards
        return cards.toMutableList().apply {
            add(target, removeAt(index))
        }
    }

    fun setVisible(cards: List<DashboardCard>, index: Int, visible: Boolean): List<DashboardCard> =
        if (index !in cards.indices) {
            cards
        } else {
            cards.toMutableList().apply { this[index] = this[index].copy(visible = visible) }
        }
}
