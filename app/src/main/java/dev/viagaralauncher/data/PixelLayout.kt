// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class LauncherMode {
    MINIMAL,
    PIXEL;

    companion object {
        fun fromName(name: String?): LauncherMode =
            runCatching { valueOf(name ?: MINIMAL.name) }.getOrDefault(MINIMAL)
    }
}

enum class PixelGridSize(val cols: Int, val rows: Int, val label: String) {
    GRID_4X5(4, 5, "4×5"),
    GRID_4X6(4, 6, "4×6"),
    GRID_5X5(5, 5, "5×5"),
    GRID_5X6(5, 6, "5×6");

    companion object {
        fun fromName(name: String?): PixelGridSize =
            runCatching { valueOf(name ?: GRID_5X5.name) }.getOrDefault(GRID_5X5)
    }
}

enum class PixelItemType {
    APP,
    FOLDER,
    WIDGET,
    AT_A_GLANCE,
}

/**
 * Single item placed on the conventional Pixel workspace or Hotseat dock.
 *
 * Dock items use [page] == [DOCK_PAGE] (-1) and [row] == 0.
 * Workspace items use [page] >= 0, [row] in `0 until rows`, [col] in `0 until cols`.
 */
@Immutable
data class PixelGridItem(
    val id: String = UUID.randomUUID().toString(),
    val type: PixelItemType,
    val page: Int,
    val row: Int,
    val col: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val appKey: String? = null,
    val folderId: String? = null,
    val widgetId: Int = -1,
    val stackedWidgetIds: List<Int> = emptyList(),
    val activeStackIndex: Int = 0,
) {
    /** Ordered list of all widget IDs hosted in this slot (1 for standalone, 2+ for a stack). */
    val allWidgetIds: List<Int>
        get() = when {
            stackedWidgetIds.isNotEmpty() -> stackedWidgetIds
            widgetId > 0 -> listOf(widgetId)
            else -> emptyList()
        }

    val isWidgetStack: Boolean
        get() = type == PixelItemType.WIDGET && allWidgetIds.size > 1

    /** Currently visible widget ID in this cell or stack. */
    val activeWidgetId: Int
        get() {
            val ids = allWidgetIds
            if (ids.isEmpty()) return widgetId
            return ids[activeStackIndex.coerceIn(0, ids.lastIndex)]
        }
}

data class GridPlacement(
    val page: Int,
    val row: Int,
    val col: Int,
)

object PixelLayoutEngine {

    const val DOCK_PAGE = -1
    const val AT_A_GLANCE_ID = "pixel_at_a_glance"

    fun reservedTopRows(page: Int, atAGlanceEnabled: Boolean): Int =
        if (page == 0 && atAGlanceEnabled) 1 else 0

    fun hasExplicitAtAGlance(items: List<PixelGridItem>): Boolean =
        items.any { it.type == PixelItemType.AT_A_GLANCE }

    /**
     * When an explicit [PixelItemType.AT_A_GLANCE] item exists in [items], its own grid bounds
     * handle collision detection so Row 0 on Page 0 is free whenever At a Glance is moved away.
     * Falls back to [reservedTopRows] for legacy layouts that have not migrated yet.
     */
    fun effectiveReservedTopRows(
        items: List<PixelGridItem>,
        page: Int,
        atAGlanceEnabled: Boolean,
    ): Int = if (hasExplicitAtAGlance(items)) 0 else reservedTopRows(page, atAGlanceEnabled)

    /**
     * Ensures [items] has a single movable [PixelItemType.AT_A_GLANCE] item when [enabled] is true,
     * or strips all At a Glance items when [enabled] is false.
     */
    fun ensureAtAGlanceItem(
        items: List<PixelGridItem>,
        cols: Int,
        rows: Int,
        enabled: Boolean,
    ): List<PixelGridItem> {
        if (!enabled) {
            return items.filterNot { it.type == PixelItemType.AT_A_GLANCE }
        }
        val minSpanX = minOf(2, cols).coerceAtLeast(1)
        val maxSpanY = minOf(2, rows).coerceAtLeast(1)
        val existing = items.firstOrNull { it.type == PixelItemType.AT_A_GLANCE }
        if (existing != null) {
            val cleaned = items.filterNot { it.type == PixelItemType.AT_A_GLANCE && it.id != existing.id }
            val safePage = existing.page.coerceAtLeast(0)
            val safeSpanX = existing.spanX.coerceIn(minSpanX, cols)
            val safeSpanY = existing.spanY.coerceIn(1, maxSpanY)
            val safeCol = existing.col.coerceIn(0, (cols - safeSpanX).coerceAtLeast(0))
            val safeRow = existing.row.coerceIn(0, (rows - safeSpanY).coerceAtLeast(0))
            return cleaned.map {
                if (it.id == existing.id) {
                    it.copy(
                        page = safePage,
                        row = safeRow,
                        col = safeCol,
                        spanX = safeSpanX,
                        spanY = safeSpanY,
                    )
                } else {
                    it
                }
            }
        }
        val defaultSpanX = cols.coerceAtLeast(1)
        val canPlaceDefault = canPlaceItem(
            items = items,
            page = 0,
            row = 0,
            col = 0,
            spanX = defaultSpanX,
            spanY = 1,
            cols = cols,
            rows = rows,
            atAGlanceEnabled = false,
        )
        val placement = if (canPlaceDefault) {
            GridPlacement(page = 0, row = 0, col = 0)
        } else {
            findFirstEmptyCell(
                items = items,
                startPage = 0,
                spanX = defaultSpanX,
                spanY = 1,
                cols = cols,
                rows = rows,
                atAGlanceEnabled = false,
            )
        }
        val atAGlanceItem = PixelGridItem(
            id = AT_A_GLANCE_ID,
            type = PixelItemType.AT_A_GLANCE,
            page = placement.page,
            row = placement.row,
            col = placement.col,
            spanX = defaultSpanX,
            spanY = 1,
        )
        return listOf(atAGlanceItem) + items
    }

    fun pageCount(items: List<PixelGridItem>): Int {
        val maxPage = items.filter { it.page >= 0 }.maxOfOrNull { it.page } ?: 0
        return (maxPage + 1).coerceAtLeast(1)
    }

    fun isCellOccupied(
        items: List<PixelGridItem>,
        page: Int,
        row: Int,
        col: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
        ignoreItemId: String? = null,
    ): Boolean {
        if (page == DOCK_PAGE) {
            if (row != 0 || col !in 0 until cols) return true
            return items.any {
                it.id != ignoreItemId &&
                    it.page == DOCK_PAGE &&
                    col in it.col until (it.col + it.spanX.coerceAtLeast(1))
            }
        }

        if (page < 0 || col !in 0 until cols || row !in 0 until rows) return true
        if (row < effectiveReservedTopRows(items, page, atAGlanceEnabled)) return true

        return items.any { item ->
            if (item.id == ignoreItemId || item.page != page) return@any false
            val sx = item.spanX.coerceAtLeast(1)
            val sy = item.spanY.coerceAtLeast(1)
            col in item.col until (item.col + sx) && row in item.row until (item.row + sy)
        }
    }

    fun canPlaceItem(
        items: List<PixelGridItem>,
        page: Int,
        row: Int,
        col: Int,
        spanX: Int,
        spanY: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
        ignoreItemId: String? = null,
    ): Boolean {
        if (spanX < 1 || spanY < 1) return false

        if (page == DOCK_PAGE) {
            if (spanX != 1 || spanY != 1 || row != 0 || col !in 0 until cols) return false
            return !isCellOccupied(items, DOCK_PAGE, 0, col, cols, rows, atAGlanceEnabled, ignoreItemId)
        }

        if (page < 0 || col < 0 || row < effectiveReservedTopRows(items, page, atAGlanceEnabled)) return false
        if (col + spanX > cols || row + spanY > rows) return false

        for (r in row until (row + spanY)) {
            for (c in col until (col + spanX)) {
                if (isCellOccupied(items, page, r, c, cols, rows, atAGlanceEnabled, ignoreItemId)) {
                    return false
                }
            }
        }
        return true
    }

    fun findItemAt(
        items: List<PixelGridItem>,
        page: Int,
        row: Int,
        col: Int,
        ignoreItemId: String? = null,
    ): PixelGridItem? {
        return items.firstOrNull { item ->
            if (item.id == ignoreItemId || item.page != page) return@firstOrNull false
            if (page == DOCK_PAGE) {
                col in item.col until (item.col + item.spanX.coerceAtLeast(1))
            } else {
                val sx = item.spanX.coerceAtLeast(1)
                val sy = item.spanY.coerceAtLeast(1)
                col in item.col until (item.col + sx) && row in item.row until (item.row + sy)
            }
        }
    }

    fun findFirstEmptyDockSlot(items: List<PixelGridItem>, cols: Int): Int? {
        for (c in 0 until cols) {
            if (!isCellOccupied(items, DOCK_PAGE, 0, c, cols, 1, atAGlanceEnabled = false)) {
                return c
            }
        }
        return null
    }

    fun findFirstEmptyCell(
        items: List<PixelGridItem>,
        startPage: Int = 0,
        spanX: Int = 1,
        spanY: Int = 1,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): GridPlacement {
        val clampedSpanX = spanX.coerceIn(1, cols)
        val totalPages = pageCount(items)
        val searchOrder = buildList {
            val safeStart = startPage.coerceAtLeast(0)
            if (safeStart < totalPages) add(safeStart)
            for (p in 0 until totalPages) {
                if (p != safeStart) add(p)
            }
        }

        for (p in searchOrder) {
            val minRow = effectiveReservedTopRows(items, p, atAGlanceEnabled)
            val maxValidSpanY = (rows - minRow).coerceAtLeast(1)
            val effectiveSpanY = spanY.coerceIn(1, maxValidSpanY)
            for (r in minRow..(rows - effectiveSpanY)) {
                for (c in 0..(cols - clampedSpanX)) {
                    if (canPlaceItem(items, p, r, c, clampedSpanX, effectiveSpanY, cols, rows, atAGlanceEnabled)) {
                        return GridPlacement(p, r, c)
                    }
                }
            }
        }

        val nextPage = totalPages
        return GridPlacement(nextPage, effectiveReservedTopRows(items, nextPage, atAGlanceEnabled), 0)
    }

    /** Appends an app shortcut to the first free workspace cell starting near [preferredPage]. */
    fun addAppToWorkspace(
        items: List<PixelGridItem>,
        appKey: String,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
        preferredPage: Int = 0,
    ): List<PixelGridItem> {
        val placement = findFirstEmptyCell(
            items = items,
            startPage = preferredPage,
            spanX = 1,
            spanY = 1,
            cols = cols,
            rows = rows,
            atAGlanceEnabled = atAGlanceEnabled,
        )
        return items + PixelGridItem(
            id = "app_${UUID.randomUUID().toString().take(8)}",
            type = PixelItemType.APP,
            page = placement.page,
            row = placement.row,
            col = placement.col,
            spanX = 1,
            spanY = 1,
            appKey = appKey,
        )
    }

    fun computeWidgetSpan(
        minWidthDp: Int,
        minHeightDp: Int,
        targetCellWidth: Int,
        targetCellHeight: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): Pair<Int, Int> {
        val maxSpanY = (rows - if (atAGlanceEnabled) 1 else 0).coerceAtLeast(1)
        val rawCols = if (targetCellWidth > 0) {
            targetCellWidth
        } else {
            ((minWidthDp + 30) / 70).coerceAtLeast(1)
        }
        val rawRows = if (targetCellHeight > 0) {
            targetCellHeight
        } else {
            ((minHeightDp + 30) / 70).coerceAtLeast(1)
        }
        return rawCols.coerceIn(1, cols) to rawRows.coerceIn(1, maxSpanY)
    }

    fun moveItem(
        items: List<PixelGridItem>,
        itemId: String,
        targetPage: Int,
        targetRow: Int,
        targetCol: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem>? {
        val item = items.firstOrNull { it.id == itemId } ?: return null
        if (targetPage == DOCK_PAGE && (item.type == PixelItemType.WIDGET || item.type == PixelItemType.AT_A_GLANCE)) {
            return null
        }
        val effectiveRow = if (targetPage == DOCK_PAGE) 0 else targetRow
        val maxSpanY = if (targetPage == DOCK_PAGE) 1 else (rows - effectiveReservedTopRows(items, targetPage, atAGlanceEnabled)).coerceAtLeast(1)
        val clampedSpanX = item.spanX.coerceIn(1, cols)
        val clampedSpanY = item.spanY.coerceIn(1, maxSpanY)
        if (!canPlaceItem(
                items = items,
                page = targetPage,
                row = effectiveRow,
                col = targetCol,
                spanX = clampedSpanX,
                spanY = clampedSpanY,
                cols = cols,
                rows = rows,
                atAGlanceEnabled = atAGlanceEnabled,
                ignoreItemId = itemId,
            )
        ) {
            return null
        }

        return items.map {
            if (it.id == itemId) {
                it.copy(
                    page = targetPage,
                    row = effectiveRow,
                    col = targetCol,
                    spanX = clampedSpanX,
                    spanY = clampedSpanY,
                )
            } else {
                it
            }
        }
    }

    /** Places a new app shortcut at the exact target cell if unoccupied and valid. */
    fun placeAppAt(
        items: List<PixelGridItem>,
        appKey: String,
        targetPage: Int,
        targetRow: Int,
        targetCol: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem>? {
        val effectiveRow = if (targetPage == DOCK_PAGE) 0 else targetRow
        if (!canPlaceItem(
                items = items,
                page = targetPage,
                row = effectiveRow,
                col = targetCol,
                spanX = 1,
                spanY = 1,
                cols = cols,
                rows = rows,
                atAGlanceEnabled = atAGlanceEnabled,
            )
        ) {
            return null
        }
        return items + PixelGridItem(
            id = "app_${UUID.randomUUID().toString().take(8)}",
            type = PixelItemType.APP,
            page = targetPage,
            row = effectiveRow,
            col = targetCol,
            spanX = 1,
            spanY = 1,
            appKey = appKey,
        )
    }

    /**
     * Merges a dragged app ([draggedAppKey], optionally already placed as [draggedItemId])
     * onto an existing app item ([targetItemId]) to form a new folder at the target's cell.
     */
    fun mergeAppsIntoFolder(
        items: List<PixelGridItem>,
        draggedItemId: String?,
        draggedAppKey: String,
        targetItemId: String,
        newFolderId: String,
    ): Pair<List<String>, List<PixelGridItem>>? {
        if (draggedItemId == targetItemId) return null
        val target = items.firstOrNull { it.id == targetItemId && it.type == PixelItemType.APP } ?: return null
        val existingKey = target.appKey ?: return null
        if (existingKey == draggedAppKey) return null

        val folderApps = listOf(existingKey, draggedAppKey).distinct()
        val updatedLayout = items
            .filterNot { draggedItemId != null && it.id == draggedItemId }
            .map {
                if (it.id == targetItemId) {
                    it.copy(
                        type = PixelItemType.FOLDER,
                        appKey = null,
                        folderId = newFolderId,
                    )
                } else {
                    it
                }
            }
        return folderApps to updatedLayout
    }

    /**
     * Adds or inserts [draggedAppKey] (optionally removing its source grid item [draggedItemId])
     * into [folder] at [insertIndex] (or appended to the end if null).
     */
    fun addAppToFolderLayout(
        items: List<PixelGridItem>,
        draggedItemId: String?,
        draggedAppKey: String,
        folder: Folder,
        insertIndex: Int? = null,
    ): Pair<Folder, List<PixelGridItem>> {
        val without = folder.apps.filterNot { it == draggedAppKey }.toMutableList()
        val idx = (insertIndex ?: without.size).coerceIn(0, without.size)
        without.add(idx, draggedAppKey)
        val updatedFolder = folder.copy(apps = without)
        val updatedLayout = if (draggedItemId != null) {
            items.filterNot { it.id == draggedItemId }
        } else {
            items
        }
        return updatedFolder to updatedLayout
    }

    /** Reorders [appKey] inside [folder] to [targetIndex]. */
    fun reorderAppInFolder(
        folder: Folder,
        appKey: String,
        targetIndex: Int,
    ): Folder {
        if (appKey !in folder.apps) return folder
        val remaining = folder.apps.filterNot { it == appKey }.toMutableList()
        val safeIdx = targetIndex.coerceIn(0, remaining.size)
        remaining.add(safeIdx, appKey)
        return folder.copy(apps = remaining)
    }

    /**
     * Moves [appKey] from [sourceFolder] onto a target workspace/dock cell.
     * Collapses [sourceFolder] to a 1x1 app tile if only 1 app remains.
     * Returns null if the target cell cannot fit a 1x1 app.
     */
    fun moveAppFromFolderToCell(
        items: List<PixelGridItem>,
        sourceFolder: Folder,
        appKey: String,
        targetPage: Int,
        targetRow: Int,
        targetCol: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): Pair<Folder?, List<PixelGridItem>>? {
        if (appKey !in sourceFolder.apps) return null
        val (updatedSource, afterRemoval) = removeAppFromFolderLayout(items, sourceFolder, appKey)
        val placed = placeAppAt(
            items = afterRemoval,
            appKey = appKey,
            targetPage = targetPage,
            targetRow = targetRow,
            targetCol = targetCol,
            cols = cols,
            rows = rows,
            atAGlanceEnabled = atAGlanceEnabled,
        ) ?: return null
        return updatedSource to placed
    }

    /**
     * Moves [appKey] from [sourceFolder] directly into [targetFolder] at [insertIndex] (or end).
     * If [sourceFolder] and [targetFolder] have the same ID, reorders [appKey] inside that folder.
     */
    fun moveAppBetweenFolders(
        items: List<PixelGridItem>,
        sourceFolder: Folder,
        appKey: String,
        targetFolder: Folder,
        insertIndex: Int? = null,
    ): Triple<Folder?, Folder, List<PixelGridItem>> {
        if (sourceFolder.id == targetFolder.id) {
            val reordered = reorderAppInFolder(sourceFolder, appKey, insertIndex ?: sourceFolder.apps.lastIndex)
            return Triple(reordered, reordered, items)
        }
        val (updatedSource, afterRemoval) = removeAppFromFolderLayout(items, sourceFolder, appKey)
        val (updatedTarget, finalLayout) = addAppToFolderLayout(
            items = afterRemoval,
            draggedItemId = null,
            draggedAppKey = appKey,
            folder = targetFolder,
            insertIndex = insertIndex,
        )
        return Triple(updatedSource, updatedTarget, finalLayout)
    }

    /**
     * Removes [appKeyToRemove] from [folder]. When 1 or fewer apps remain, collapses the folder
     * back into a single 1x1 app tile (or removes it if empty) and returns a null [Folder] signal
     * indicating the folder record should be deleted.
     */
    fun removeAppFromFolderLayout(
        items: List<PixelGridItem>,
        folder: Folder,
        appKeyToRemove: String,
    ): Pair<Folder?, List<PixelGridItem>> {
        val remaining = folder.apps.filterNot { it == appKeyToRemove }
        if (remaining.size <= 1) {
            val survivor = remaining.firstOrNull()
            val updatedLayout = items.mapNotNull { item ->
                if (item.folderId == folder.id) {
                    if (survivor != null) {
                        item.copy(
                            type = PixelItemType.APP,
                            appKey = survivor,
                            folderId = null,
                            spanX = 1,
                            spanY = 1,
                        )
                    } else {
                        null
                    }
                } else {
                    item
                }
            }
            return null to updatedLayout
        }
        return folder.copy(apps = remaining) to items
    }

    fun resizeWidget(
        items: List<PixelGridItem>,
        itemId: String,
        newRow: Int,
        newCol: Int,
        newSpanX: Int,
        newSpanY: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem>? = resizeItem(
        items = items,
        itemId = itemId,
        newRow = newRow,
        newCol = newCol,
        newSpanX = newSpanX,
        newSpanY = newSpanY,
        cols = cols,
        rows = rows,
        atAGlanceEnabled = atAGlanceEnabled,
    )

    /**
     * Resizes a workspace widget or flexible folder to the requested bounds.
     * Supports direct resizing as well as smart inward anchoring when enlarging from an edge.
     */
    fun resizeItem(
        items: List<PixelGridItem>,
        itemId: String,
        newRow: Int,
        newCol: Int,
        newSpanX: Int,
        newSpanY: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
        autoAnchorInward: Boolean = false,
    ): List<PixelGridItem>? {
        val item = items.firstOrNull {
            it.id == itemId && (
                it.type == PixelItemType.WIDGET ||
                    it.type == PixelItemType.FOLDER ||
                    it.type == PixelItemType.AT_A_GLANCE
                )
        } ?: return null
        if (item.page < 0) return null
        val minRow = effectiveReservedTopRows(items, item.page, atAGlanceEnabled)
        val minSpanX = if (item.type == PixelItemType.AT_A_GLANCE) minOf(2, cols).coerceAtLeast(1) else 1
        val maxSpanYLimit = if (item.type == PixelItemType.AT_A_GLANCE) {
            minOf(2, (rows - minRow).coerceAtLeast(1))
        } else {
            (rows - minRow).coerceAtLeast(1)
        }
        val clampedSpanX = newSpanX.coerceIn(minSpanX, cols)
        val clampedSpanY = newSpanY.coerceIn(1, maxSpanYLimit)
        val targetCol = if (autoAnchorInward) {
            newCol.coerceIn(0, (cols - clampedSpanX).coerceAtLeast(0))
        } else {
            newCol
        }
        val targetRow = if (autoAnchorInward) {
            newRow.coerceIn(minRow, (rows - clampedSpanY).coerceAtLeast(minRow))
        } else {
            newRow
        }
        if (!canPlaceItem(
                items = items,
                page = item.page,
                row = targetRow,
                col = targetCol,
                spanX = clampedSpanX,
                spanY = clampedSpanY,
                cols = cols,
                rows = rows,
                atAGlanceEnabled = atAGlanceEnabled,
                ignoreItemId = itemId,
            )
        ) {
            return null
        }
        return items.map {
            if (it.id == itemId) {
                it.copy(row = targetRow, col = targetCol, spanX = clampedSpanX, spanY = clampedSpanY)
            } else {
                it
            }
        }
    }

    /**
     * Combines a dragged widget (or widget stack) onto an existing target workspace widget,
     * adopting the target's footprint and bringing the newly stacked widget to the top.
     */
    fun stackWidgets(
        items: List<PixelGridItem>,
        draggedItemId: String,
        targetItemId: String,
    ): List<PixelGridItem>? {
        if (draggedItemId == targetItemId) return null
        val dragged = items.firstOrNull { it.id == draggedItemId && it.type == PixelItemType.WIDGET } ?: return null
        val target = items.firstOrNull { it.id == targetItemId && it.type == PixelItemType.WIDGET && it.page >= 0 } ?: return null
        val combined = (target.allWidgetIds + dragged.allWidgetIds).filter { it > 0 }.distinct()
        if (combined.size < 2) return null
        val newActiveIdx = combined.lastIndex
        return items
            .filterNot { it.id == draggedItemId }
            .map {
                if (it.id == targetItemId) {
                    it.copy(
                        widgetId = combined[newActiveIdx],
                        stackedWidgetIds = combined,
                        activeStackIndex = newActiveIdx,
                    )
                } else {
                    it
                }
            }
    }

    /** Appends a newly bound Android widget ID directly into an existing workspace widget or stack. */
    fun addWidgetIdToStack(
        items: List<PixelGridItem>,
        targetItemId: String,
        newWidgetId: Int,
    ): List<PixelGridItem>? {
        if (newWidgetId <= 0) return null
        val target = items.firstOrNull { it.id == targetItemId && it.type == PixelItemType.WIDGET } ?: return null
        val combined = (target.allWidgetIds + newWidgetId).filter { it > 0 }.distinct()
        if (combined.isEmpty()) return null
        val newActiveIdx = combined.lastIndex
        return items.map {
            if (it.id == targetItemId) {
                it.copy(
                    widgetId = combined[newActiveIdx],
                    stackedWidgetIds = if (combined.size > 1) combined else emptyList(),
                    activeStackIndex = if (combined.size > 1) newActiveIdx else 0,
                )
            } else {
                it
            }
        }
    }

    /** Switches the active visible card inside a widget stack. */
    fun setActiveStackIndex(
        items: List<PixelGridItem>,
        itemId: String,
        newIndex: Int,
    ): List<PixelGridItem> {
        return items.map { item ->
            if (item.id == itemId && item.type == PixelItemType.WIDGET) {
                val ids = item.allWidgetIds
                if (ids.size > 1) {
                    val safeIdx = newIndex.coerceIn(0, ids.lastIndex)
                    item.copy(
                        widgetId = ids[safeIdx],
                        stackedWidgetIds = ids,
                        activeStackIndex = safeIdx,
                    )
                } else {
                    item
                }
            } else {
                item
            }
        }
    }

    /** Reorders widget IDs inside a stack while keeping the active widget selected. */
    fun reorderWidgetStack(
        items: List<PixelGridItem>,
        itemId: String,
        newOrder: List<Int>,
        activeWidgetId: Int? = null,
    ): List<PixelGridItem> {
        val cleaned = newOrder.filter { it > 0 }.distinct()
        if (cleaned.isEmpty()) return items
        return items.map { item ->
            if (item.id == itemId && item.type == PixelItemType.WIDGET) {
                val targetActive = activeWidgetId?.let { cleaned.indexOf(it) }?.takeIf { it >= 0 }
                    ?: item.activeStackIndex.coerceIn(0, cleaned.lastIndex)
                item.copy(
                    widgetId = cleaned[targetActive],
                    stackedWidgetIds = if (cleaned.size > 1) cleaned else emptyList(),
                    activeStackIndex = if (cleaned.size > 1) targetActive else 0,
                )
            } else {
                item
            }
        }
    }

    /**
     * Removes [widgetIdToRemove] from any matching standalone widget or widget stack.
     * If a stack drops to a single widget, unwraps it cleanly back into a standalone widget.
     */
    fun removeWidgetById(
        items: List<PixelGridItem>,
        widgetIdToRemove: Int,
    ): List<PixelGridItem> {
        if (widgetIdToRemove <= 0) return items
        return items.mapNotNull { item ->
            if (item.type != PixelItemType.WIDGET) return@mapNotNull item
            val ids = item.allWidgetIds
            if (widgetIdToRemove !in ids) return@mapNotNull item
            val remaining = ids.filterNot { it == widgetIdToRemove }
            when {
                remaining.isEmpty() -> null
                remaining.size == 1 -> item.copy(
                    widgetId = remaining.first(),
                    stackedWidgetIds = emptyList(),
                    activeStackIndex = 0,
                )
                else -> {
                    val newIdx = item.activeStackIndex.coerceIn(0, remaining.lastIndex)
                    item.copy(
                        widgetId = remaining[newIdx],
                        stackedWidgetIds = remaining,
                        activeStackIndex = newIdx,
                    )
                }
            }
        }
    }

    /**
     * Extracts [widgetIdToExtract] out of [stackItemId] and places it onto the nearest free
     * workspace cell while keeping the remaining widget(s) in the original slot.
     */
    fun unstackWidget(
        items: List<PixelGridItem>,
        stackItemId: String,
        widgetIdToExtract: Int,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem> {
        val stack = items.firstOrNull { it.id == stackItemId && it.type == PixelItemType.WIDGET } ?: return items
        val ids = stack.allWidgetIds
        if (ids.size <= 1 || widgetIdToExtract !in ids) return items
        val afterRemoval = removeWidgetById(items, widgetIdToExtract)
        val placement = findFirstEmptyCell(
            items = afterRemoval,
            startPage = maxOf(0, stack.page),
            spanX = stack.spanX,
            spanY = stack.spanY,
            cols = cols,
            rows = rows,
            atAGlanceEnabled = atAGlanceEnabled,
        )
        val maxSpanY = (rows - effectiveReservedTopRows(afterRemoval, placement.page, atAGlanceEnabled)).coerceAtLeast(1)
        return afterRemoval + PixelGridItem(
            type = PixelItemType.WIDGET,
            page = placement.page,
            row = placement.row,
            col = placement.col,
            spanX = stack.spanX.coerceIn(1, cols),
            spanY = stack.spanY.coerceIn(1, maxSpanY),
            widgetId = widgetIdToExtract,
        )
    }

    fun reconcileLayout(
        items: List<PixelGridItem>,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem> {
        val hasExplicit = hasExplicitAtAGlance(items)
        val effectiveAtAGlanceReserve = if (hasExplicit) false else atAGlanceEnabled
        val orderedItems = if (hasExplicit) {
            items.filter { it.type == PixelItemType.AT_A_GLANCE } +
                items.filterNot { it.type == PixelItemType.AT_A_GLANCE }
        } else {
            items
        }
        val valid = mutableListOf<PixelGridItem>()
        val overflow = mutableListOf<PixelGridItem>()

        for (item in orderedItems) {
            if (item.page == DOCK_PAGE && item.type != PixelItemType.AT_A_GLANCE && item.type != PixelItemType.WIDGET) {
                if (item.col in 0 until cols &&
                    canPlaceItem(valid, DOCK_PAGE, 0, item.col, 1, 1, cols, rows, effectiveAtAGlanceReserve)
                ) {
                    valid += item.copy(row = 0, spanX = 1, spanY = 1)
                } else {
                    overflow += item
                }
            } else {
                val safePage = item.page.coerceAtLeast(0)
                val minRow = reservedTopRows(safePage, effectiveAtAGlanceReserve)
                val minSpanX = if (item.type == PixelItemType.AT_A_GLANCE) minOf(2, cols).coerceAtLeast(1) else 1
                val maxSpanY = if (item.type == PixelItemType.AT_A_GLANCE) {
                    minOf(2, (rows - minRow).coerceAtLeast(1))
                } else {
                    (rows - minRow).coerceAtLeast(1)
                }
                val clampedSpanX = item.spanX.coerceIn(minSpanX, cols)
                val clampedSpanY = item.spanY.coerceIn(1, maxSpanY)
                if (canPlaceItem(valid, safePage, item.row, item.col, clampedSpanX, clampedSpanY, cols, rows, effectiveAtAGlanceReserve)) {
                    valid += item.copy(page = safePage, spanX = clampedSpanX, spanY = clampedSpanY)
                } else {
                    overflow += item.copy(page = safePage, spanX = clampedSpanX, spanY = clampedSpanY)
                }
            }
        }

        for (item in overflow) {
            if (item.page == DOCK_PAGE && item.type != PixelItemType.AT_A_GLANCE && item.type != PixelItemType.WIDGET) {
                val freeDock = findFirstEmptyDockSlot(valid, cols)
                if (freeDock != null) {
                    valid += item.copy(row = 0, col = freeDock, spanX = 1, spanY = 1)
                    continue
                }
            }
            val placement = findFirstEmptyCell(
                items = valid,
                startPage = item.page.coerceAtLeast(0),
                spanX = item.spanX,
                spanY = item.spanY,
                cols = cols,
                rows = rows,
                atAGlanceEnabled = effectiveAtAGlanceReserve,
            )
            val minRow = reservedTopRows(placement.page, effectiveAtAGlanceReserve)
            val minSpanX = if (item.type == PixelItemType.AT_A_GLANCE) minOf(2, cols).coerceAtLeast(1) else 1
            val maxSpanY = if (item.type == PixelItemType.AT_A_GLANCE) {
                minOf(2, (rows - minRow).coerceAtLeast(1))
            } else {
                (rows - minRow).coerceAtLeast(1)
            }
            valid += item.copy(
                page = placement.page,
                row = placement.row,
                col = placement.col,
                spanX = item.spanX.coerceIn(minSpanX, cols),
                spanY = item.spanY.coerceIn(1, maxSpanY),
            )
        }
        return valid
    }

    fun pruneInvalidItems(
        items: List<PixelGridItem>,
        validAppKeys: Set<String>,
        validFolderIds: Set<String>,
        validWidgetIds: Set<Int>,
    ): List<PixelGridItem> {
        return items.mapNotNull { item ->
            when (item.type) {
                PixelItemType.APP -> item.takeIf { it.appKey != null && it.appKey in validAppKeys }
                PixelItemType.FOLDER -> item.takeIf { it.folderId != null && it.folderId in validFolderIds }
                PixelItemType.AT_A_GLANCE -> item
                PixelItemType.WIDGET -> {
                    val kept = item.allWidgetIds.filter { it > 0 && it in validWidgetIds }
                    when {
                        kept.isEmpty() -> null
                        kept.size == 1 -> item.copy(
                            widgetId = kept.first(),
                            stackedWidgetIds = emptyList(),
                            activeStackIndex = 0,
                        )
                        else -> {
                            val idx = item.activeStackIndex.coerceIn(0, kept.lastIndex)
                            item.copy(
                                widgetId = kept[idx],
                                stackedWidgetIds = kept,
                                activeStackIndex = idx,
                            )
                        }
                    }
                }
            }
        }
    }

    /** Removes [pageToRemove] from workspace items and shifts higher page indices down by one. */
    fun removePage(items: List<PixelGridItem>, pageToRemove: Int): List<PixelGridItem> {
        if (pageToRemove < 0) return items
        return items.mapNotNull { item ->
            when {
                item.page == pageToRemove -> null
                item.page > pageToRemove -> item.copy(page = item.page - 1)
                else -> item
            }
        }
    }

    /**
     * Seeds an initial Pixel layout from the user's existing favorites and installed apps
     * when switching to Pixel mode for the first time.
     */
    fun buildInitialLayout(
        favoriteTokens: List<String>,
        appsByKey: Map<String, AppInfo>,
        foldersById: Map<String, Folder>,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem> {
        val result = mutableListOf<PixelGridItem>()
        val usedAppKeys = mutableSetOf<String>()
        val usedFolderIds = mutableSetOf<String>()

        // 1. Seed Hotseat Dock from first [cols] favorites
        var dockCol = 0
        val remainingFavorites = mutableListOf<String>()
        for (token in favoriteTokens) {
            val folderId = folderIdFromToken(token)
            if (folderId != null) {
                val folder = foldersById[folderId] ?: continue
                if (!usedFolderIds.add(folderId)) continue
                if (dockCol < cols) {
                    result += PixelGridItem(
                        type = PixelItemType.FOLDER,
                        page = DOCK_PAGE,
                        row = 0,
                        col = dockCol++,
                        folderId = folder.id,
                    )
                } else {
                    remainingFavorites += token
                }
            } else {
                val app = appsByKey[token] ?: continue
                if (!usedAppKeys.add(app.key)) continue
                if (dockCol < cols) {
                    result += PixelGridItem(
                        type = PixelItemType.APP,
                        page = DOCK_PAGE,
                        row = 0,
                        col = dockCol++,
                        appKey = app.key,
                    )
                } else {
                    remainingFavorites += token
                }
            }
        }

        // Fill remaining dock slots with common essential apps if available
        if (dockCol < cols) {
            val essentialKeywords = listOf("dialer", "phone", "contacts", "messaging", "mms", "sms", "chrome", "browser", "firefox", "camera", "gallery", "photos", "settings")
            val candidates = appsByKey.values
                .filter { it.key !in usedAppKeys }
                .sortedWith(
                    compareByDescending<AppInfo> { app ->
                        val pkg = app.packageName.lowercase()
                        essentialKeywords.any { pkg.contains(it) }
                    }.thenBy { it.label.lowercase() }
                )
            for (app in candidates) {
                if (dockCol >= cols) break
                usedAppKeys.add(app.key)
                result += PixelGridItem(
                    type = PixelItemType.APP,
                    page = DOCK_PAGE,
                    row = 0,
                    col = dockCol++,
                    appKey = app.key,
                )
            }
        }

        // 2. Seed At a Glance at Page 0 Row 0 when enabled
        if (atAGlanceEnabled) {
            result += PixelGridItem(
                id = AT_A_GLANCE_ID,
                type = PixelItemType.AT_A_GLANCE,
                page = 0,
                row = 0,
                col = 0,
                spanX = cols.coerceAtLeast(1),
                spanY = 1,
            )
        }

        // 3. Place remaining favorites onto Page 0 (below At a Glance)
        val minRow = reservedTopRows(0, atAGlanceEnabled)
        for (token in remainingFavorites) {
            val placement = findFirstEmptyCell(result, 0, 1, 1, cols, rows, atAGlanceEnabled)
            val folderId = folderIdFromToken(token)
            if (folderId != null && folderId in foldersById) {
                result += PixelGridItem(
                    type = PixelItemType.FOLDER,
                    page = placement.page,
                    row = placement.row,
                    col = placement.col,
                    folderId = folderId,
                )
            } else if (token in appsByKey) {
                result += PixelGridItem(
                    type = PixelItemType.APP,
                    page = placement.page,
                    row = placement.row,
                    col = placement.col,
                    appKey = token,
                )
            }
        }

        // 4. If workspace page 0 has no apps/folders/widgets yet, seed up to one neat bottom row of apps
        if (result.none { it.page >= 0 && it.type != PixelItemType.AT_A_GLANCE }) {
            val targetRow = (rows - 1).coerceAtLeast(minRow)
            val extraApps = appsByKey.values
                .filter { it.key !in usedAppKeys }
                .sortedBy { it.label.lowercase() }
                .take(cols)
            extraApps.forEachIndexed { idx, app ->
                usedAppKeys.add(app.key)
                result += PixelGridItem(
                    type = PixelItemType.APP,
                    page = 0,
                    row = targetRow,
                    col = idx,
                    appKey = app.key,
                )
            }
        }

        return result
    }

    fun encode(items: List<PixelGridItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("type", item.type.name)
                    put("page", item.page)
                    put("row", item.row)
                    put("col", item.col)
                    put("spanX", item.spanX)
                    put("spanY", item.spanY)
                    if (item.appKey != null) put("appKey", item.appKey)
                    if (item.folderId != null) put("folderId", item.folderId)
                    val activeWid = item.activeWidgetId
                    if (activeWid > 0) put("widgetId", activeWid)
                    val stackIds = item.allWidgetIds
                    if (item.type == PixelItemType.WIDGET && stackIds.size > 1) {
                        put("stackedWidgetIds", JSONArray(stackIds))
                        put("activeStackIndex", item.activeStackIndex.coerceIn(0, stackIds.lastIndex))
                    }
                }
            )
        }
        return arr.toString()
    }

    fun decode(jsonStr: String?): List<PixelGridItem> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            val out = mutableListOf<PixelGridItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = runCatching { PixelItemType.valueOf(obj.getString("type")) }.getOrNull() ?: continue
                val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                val appKey = if (obj.isNull("appKey")) null else obj.optString("appKey", "").takeIf { it.isNotBlank() }
                val folderId = if (obj.isNull("folderId")) null else obj.optString("folderId", "").takeIf { it.isNotBlank() }
                val widgetId = obj.optInt("widgetId", -1)
                val stackJson = obj.optJSONArray("stackedWidgetIds")
                val stackedIds = buildList {
                    if (stackJson != null) {
                        for (j in 0 until stackJson.length()) {
                            val wid = stackJson.optInt(j, -1)
                            if (wid > 0 && wid !in this) add(wid)
                        }
                    }
                }
                val normalizedStack = if (type == PixelItemType.WIDGET && stackedIds.size > 1) stackedIds else emptyList()
                val activeIdx = if (normalizedStack.isNotEmpty()) {
                    obj.optInt("activeStackIndex", 0).coerceIn(0, normalizedStack.lastIndex)
                } else {
                    0
                }
                val resolvedWidgetId = if (normalizedStack.isNotEmpty()) normalizedStack[activeIdx] else widgetId
                out += PixelGridItem(
                    id = id,
                    type = type,
                    page = obj.optInt("page", 0),
                    row = obj.optInt("row", 0),
                    col = obj.optInt("col", 0),
                    spanX = obj.optInt("spanX", 1).coerceAtLeast(1),
                    spanY = obj.optInt("spanY", 1).coerceAtLeast(1),
                    appKey = appKey,
                    folderId = folderId,
                    widgetId = resolvedWidgetId,
                    stackedWidgetIds = normalizedStack,
                    activeStackIndex = activeIdx,
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
