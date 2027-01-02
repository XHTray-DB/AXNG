package com.v2ray.ang.extension

/**
 * Moves an item to another index while preserving the relative order of the remaining items.
 */
internal fun <T> MutableList<T>.moveItem(fromIndex: Int, toIndex: Int): Boolean {
    if (fromIndex !in indices || toIndex !in indices || fromIndex == toIndex) return false
    add(toIndex, removeAt(fromIndex))
    return true
}

internal fun MutableList<String>.moveGuid(fromGuid: String, toGuid: String): Boolean =
    moveItem(indexOf(fromGuid), indexOf(toGuid))

/** Moves the selected items as one stable block to the dragged item's drop position. */
internal fun <T> MutableList<T>.moveItems(
    selectedGuids: Set<String>,
    fromGuid: String,
    toGuid: String,
    guid: (T) -> String,
): Boolean {
    val items = toList()
    val fromIndex = items.indexOfFirst { guid(it) == fromGuid }
    val toIndex = items.indexOfFirst { guid(it) == toGuid }
    if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return false

    val movingGuids = selectedGuids + fromGuid
    if (toGuid in movingGuids) return false
    val moving = items.filter { guid(it) in movingGuids }
    val remaining = items.filterNot { guid(it) in movingGuids }.toMutableList()
    val targetIndex = remaining.indexOfFirst { guid(it) == toGuid }
    if (targetIndex < 0) return false
    val insertionIndex = targetIndex + if (fromIndex < toIndex) 1 else 0
    val reordered = remaining.apply { addAll(insertionIndex, moving) }
    if (reordered == items) return false

    clear()
    addAll(reordered)
    return true
}
