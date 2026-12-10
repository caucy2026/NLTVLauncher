package com.lakefront.tvlauncher.logic

internal object GtvLayout {
    const val HOME_APPS = "home:apps"
    const val STORE = "featured:store"
    const val COLUMNS = 6

    /** The incoming publisher order is retained; no partner branding is inferred. */
    fun shelves(posterRows: List<PosterRow>): List<String> =
        posterRows.filter { it.posters.isNotEmpty() }.map { it.id }.toMutableList().apply {
            add(if (isEmpty()) 0 else 1, HOME_APPS)
        }

    fun featuredKey(index: Int) = "featured:$index"

    /** Fixed six-column remote navigation: no wrapping or diagonal jumps. */
    fun featuredNeighbor(index: Int, columns: Int, size: Int, x: Int, y: Int): Int? {
        if (columns <= 0 || index !in 0 until size || (x == 0) == (y == 0) ||
            x !in -1..1 || y !in -1..1
        ) return null
        val column = index % columns
        if (x != 0 && column + x !in 0 until columns) return null
        return (index + x + y * columns).takeIf { it in 0 until size }
    }

    fun restore(saved: String?, keys: List<String>): String? =
        saved?.takeIf { it in keys } ?: keys.firstOrNull()
}
