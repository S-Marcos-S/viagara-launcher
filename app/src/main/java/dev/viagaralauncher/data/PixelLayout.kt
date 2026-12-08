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
    WIDGET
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
)

data class GridPlacement(
    val page: Int,
    val row: Int,
    val col: Int,
)

object PixelLayoutEngine {

    const val DOCK_PAGE = -1

    fun reservedTopRows(page: Int, atAGlanceEnabled: Boolean): Int =
        if (page == 0 && atAGlanceEnabled) 1 else 0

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
        if (row < reservedTopRows(page, atAGlanceEnabled)) return true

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

        if (page < 0 || col < 0 || row < reservedTopRows(page, atAGlanceEnabled)) return false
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
            val minRow = reservedTopRows(p, atAGlanceEnabled)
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
        return GridPlacement(nextPage, reservedTopRows(nextPage, atAGlanceEnabled), 0)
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
        val effectiveRow = if (targetPage == DOCK_PAGE) 0 else targetRow
        val maxSpanY = if (targetPage == DOCK_PAGE) 1 else (rows - reservedTopRows(targetPage, atAGlanceEnabled)).coerceAtLeast(1)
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
     * Adds [draggedAppKey] (optionally removing its source grid item [draggedItemId]) into [folder].
     */
    fun addAppToFolderLayout(
        items: List<PixelGridItem>,
        draggedItemId: String?,
        draggedAppKey: String,
        folder: Folder,
    ): Pair<Folder, List<PixelGridItem>> {
        val updatedFolder = folder.copy(apps = (folder.apps + draggedAppKey).distinct())
        val updatedLayout = if (draggedItemId != null) {
            items.filterNot { it.id == draggedItemId }
        } else {
            items
        }
        return updatedFolder to updatedLayout
    }

    /**
     * Removes [appKeyToRemove] from [folder]. When 1 or fewer apps remain, collapses the folder
     * back into a single app tile (or removes it if empty) and returns a null [Folder] signal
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
                    if (survivor != null) item.copy(type = PixelItemType.APP, appKey = survivor, folderId = null)
                    else null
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
    ): List<PixelGridItem>? {
        val item = items.firstOrNull { it.id == itemId && it.type == PixelItemType.WIDGET } ?: return null
        if (!canPlaceItem(
                items = items,
                page = item.page,
                row = newRow,
                col = newCol,
                spanX = newSpanX,
                spanY = newSpanY,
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
                it.copy(row = newRow, col = newCol, spanX = newSpanX, spanY = newSpanY)
            } else {
                it
            }
        }
    }

    fun reconcileLayout(
        items: List<PixelGridItem>,
        cols: Int,
        rows: Int,
        atAGlanceEnabled: Boolean,
    ): List<PixelGridItem> {
        val valid = mutableListOf<PixelGridItem>()
        val overflow = mutableListOf<PixelGridItem>()

        for (item in items) {
            if (item.page == DOCK_PAGE) {
                if (item.col in 0 until cols &&
                    canPlaceItem(valid, DOCK_PAGE, 0, item.col, 1, 1, cols, rows, atAGlanceEnabled)
                ) {
                    valid += item.copy(row = 0, spanX = 1, spanY = 1)
                } else {
                    overflow += item
                }
            } else {
                val minRow = reservedTopRows(item.page, atAGlanceEnabled)
                val maxSpanY = (rows - minRow).coerceAtLeast(1)
                val clampedSpanX = item.spanX.coerceIn(1, cols)
                val clampedSpanY = item.spanY.coerceIn(1, maxSpanY)
                if (canPlaceItem(valid, item.page, item.row, item.col, clampedSpanX, clampedSpanY, cols, rows, atAGlanceEnabled)) {
                    valid += item.copy(spanX = clampedSpanX, spanY = clampedSpanY)
                } else {
                    overflow += item.copy(spanX = clampedSpanX, spanY = clampedSpanY)
                }
            }
        }

        for (item in overflow) {
            if (item.page == DOCK_PAGE) {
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
                atAGlanceEnabled = atAGlanceEnabled,
            )
            val maxSpanY = (rows - reservedTopRows(placement.page, atAGlanceEnabled)).coerceAtLeast(1)
            valid += item.copy(
                page = placement.page,
                row = placement.row,
                col = placement.col,
                spanX = item.spanX.coerceIn(1, cols),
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
        return items.filter { item ->
            when (item.type) {
                PixelItemType.APP -> item.appKey != null && item.appKey in validAppKeys
                PixelItemType.FOLDER -> item.folderId != null && item.folderId in validFolderIds
                PixelItemType.WIDGET -> item.widgetId > 0 && item.widgetId in validWidgetIds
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

        // 2. Place remaining favorites onto Page 0 (bottom-up or top-down below At a Glance)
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

        // 3. If workspace page 0 has no items yet, seed up to one neat bottom row of apps
        if (result.none { it.page >= 0 }) {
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
                    if (item.widgetId > 0) put("widgetId", item.widgetId)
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
                    widgetId = widgetId,
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
