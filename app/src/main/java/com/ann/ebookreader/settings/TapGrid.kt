package com.ann.ebookreader.settings

/** What a tap on the page being read can do. Pages and chapters go by reading order, also from right to left. */
enum class TapAction { PREVIOUS_PAGE, NEXT_PAGE, PREVIOUS_CHAPTER, NEXT_CHAPTER, MENU, BOOKMARK, FULL_SCREEN, NOTHING }

/** The screen in three rows of three cells, from the top left, each with an action of its own. [needsMenu]: one of them has to show the menu. */
@ConsistentCopyVisibility
data class TapGrid private constructor(val cells: List<TapAction>, private val needsMenu: Boolean) {

    val hasMenu: Boolean get() = TapAction.MENU in cells

    /** The action at a point, given as parts of the width and height. */
    fun at(x: Float, y: Float): TapAction = cells[third(y) * SIDE + third(x)]

    private fun third(part: Float) = (part * SIDE).toInt().coerceIn(0, SIDE - 1)

    fun with(cell: Int, action: TapAction, requireMenu: Boolean = needsMenu): TapGrid =
        of(cells.mapIndexed { i, old -> if (i == cell) action else old }, needsMenu, requireMenu)

    /** False when [cell] is the last one for the menu across this grid (and the companion grid if [otherHasMenu]) and [action] would take it away. */
    fun keepsMenu(cell: Int, action: TapAction, otherHasMenu: Boolean = !needsMenu): Boolean =
        otherHasMenu || action == TapAction.MENU || cells.withIndex().any { (i, now) -> i != cell && now == TapAction.MENU }

    /** Books read from right to left go on at the left, unless the reader arranged the cells. */
    fun inDirection(rightToLeft: Boolean): TapGrid =
        if (rightToLeft && this == DEFAULT) TapGrid(cells.chunked(SIDE).flatMap { it.reversed() }, needsMenu) else this

    override fun toString() = cells.joinToString(",") { it.name }

    companion object {
        const val SIDE = 3
        internal const val CENTRE = 4

        val DEFAULT = TapGrid(List(SIDE) { listOf(TapAction.PREVIOUS_PAGE, TapAction.MENU, TapAction.NEXT_PAGE) }.flatten(), needsMenu = true)

        /** For a finger that stays, which does nothing until the reader chooses. */
        val HOLD_DEFAULT = TapGrid(List(SIDE * SIDE) { TapAction.NOTHING }, needsMenu = false)

        /** Without any cell for the menu nobody could get back to the settings, so the centre keeps it. */
        private fun of(cells: List<TapAction>, needsMenu: Boolean, requireMenu: Boolean = needsMenu) = TapGrid(
            cells = if (!requireMenu || TapAction.MENU in cells) cells else cells.mapIndexed { i, action -> if (i == CENTRE) TapAction.MENU else action },
            needsMenu = needsMenu,
        )

        /** Null when [text] is not what [toString] writes. */
        fun parse(text: String, needsMenu: Boolean = true, requireMenu: Boolean = needsMenu): TapGrid? {
            val cells = text.split(',').map { name -> TapAction.entries.find { it.name == name } ?: return null }
            return if (cells.size == SIDE * SIDE) of(cells, needsMenu, requireMenu) else null
        }
    }
}
