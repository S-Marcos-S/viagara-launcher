// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelLayoutTest {

    @Test
    fun `page 0 reserves row 0 when At a Glance is enabled`() {
        assertEquals(1, PixelLayoutEngine.reservedTopRows(page = 0, atAGlanceEnabled = true))
        assertEquals(0, PixelLayoutEngine.reservedTopRows(page = 0, atAGlanceEnabled = false))
        assertEquals(0, PixelLayoutEngine.reservedTopRows(page = 1, atAGlanceEnabled = true))
    }

    @Test
    fun `cannot place item in reserved At a Glance row on page 0`() {
        val allowed = PixelLayoutEngine.canPlaceItem(
            items = emptyList(),
            page = 0,
            row = 0,
            col = 0,
            spanX = 1,
            spanY = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertFalse(allowed)

        val allowedPage1 = PixelLayoutEngine.canPlaceItem(
            items = emptyList(),
            page = 1,
            row = 0,
            col = 0,
            spanX = 1,
            spanY = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertTrue(allowedPage1)
    }

    @Test
    fun `multi-span widget collision detection blocks overlapping placement`() {
        val widget = PixelGridItem(
            id = "w1",
            type = PixelItemType.WIDGET,
            page = 0,
            row = 1,
            col = 0,
            spanX = 2,
            spanY = 2,
            widgetId = 42,
        )

        val overlaps = PixelLayoutEngine.canPlaceItem(
            items = listOf(widget),
            page = 0,
            row = 2,
            col = 1,
            spanX = 1,
            spanY = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertFalse(overlaps)

        val adjacent = PixelLayoutEngine.canPlaceItem(
            items = listOf(widget),
            page = 0,
            row = 1,
            col = 2,
            spanX = 2,
            spanY = 2,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertTrue(adjacent)
    }

    @Test
    fun `findFirstEmptyCell overflows to next page when current page is full`() {
        val items = mutableListOf<PixelGridItem>()
        for (r in 1 until 5) {
            for (c in 0 until 4) {
                items += PixelGridItem(
                    id = "a_${r}_$c",
                    type = PixelItemType.APP,
                    page = 0,
                    row = r,
                    col = c,
                    appKey = "pkg/$r$c",
                )
            }
        }

        val placement = PixelLayoutEngine.findFirstEmptyCell(
            items = items,
            startPage = 0,
            spanX = 1,
            spanY = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertEquals(1, placement.page)
        assertEquals(0, placement.row)
        assertEquals(0, placement.col)
    }

    @Test
    fun `moveItem relocates across workspace and Hotseat dock`() {
        val app = PixelGridItem(
            id = "app1",
            type = PixelItemType.APP,
            page = 0,
            row = 1,
            col = 0,
            appKey = "com.example/Main",
        )
        val movedToDock = PixelLayoutEngine.moveItem(
            items = listOf(app),
            itemId = "app1",
            targetPage = PixelLayoutEngine.DOCK_PAGE,
            targetRow = 0,
            targetCol = 2,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(movedToDock)
        assertEquals(PixelLayoutEngine.DOCK_PAGE, movedToDock!!.single().page)
        assertEquals(2, movedToDock.single().col)

        val invalidWidget = PixelGridItem(
            id = "w1",
            type = PixelItemType.WIDGET,
            page = 0,
            row = 1,
            col = 0,
            spanX = 2,
            spanY = 2,
            widgetId = 10,
        )
        val widgetInDock = PixelLayoutEngine.moveItem(
            items = listOf(invalidWidget),
            itemId = "w1",
            targetPage = PixelLayoutEngine.DOCK_PAGE,
            targetRow = 0,
            targetCol = 0,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNull(widgetInDock)
    }

    @Test
    fun `resizeWidget updates span when unobstructed and rejects collision`() {
        val widget = PixelGridItem(
            id = "w1",
            type = PixelItemType.WIDGET,
            page = 0,
            row = 1,
            col = 0,
            spanX = 2,
            spanY = 1,
            widgetId = 5,
        )
        val blocker = PixelGridItem(
            id = "a1",
            type = PixelItemType.APP,
            page = 0,
            row = 2,
            col = 1,
            appKey = "com.blocker/Main",
        )

        val grownHorizontal = PixelLayoutEngine.resizeWidget(
            items = listOf(widget, blocker),
            itemId = "w1",
            newRow = 1,
            newCol = 0,
            newSpanX = 4,
            newSpanY = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(grownHorizontal)
        assertEquals(4, grownHorizontal!!.first { it.id == "w1" }.spanX)

        val blockedVertical = PixelLayoutEngine.resizeWidget(
            items = listOf(widget, blocker),
            itemId = "w1",
            newRow = 1,
            newCol = 0,
            newSpanX = 2,
            newSpanY = 2,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNull(blockedVertical)
    }

    @Test
    fun `reconcileLayout reflows colliding items when grid shrinks or At a Glance toggles`() {
        val dockItem = PixelGridItem(
            id = "dock5",
            type = PixelItemType.APP,
            page = PixelLayoutEngine.DOCK_PAGE,
            row = 0,
            col = 4,
            appKey = "com.five/Main",
        )
        val topItem = PixelGridItem(
            id = "top0",
            type = PixelItemType.APP,
            page = 0,
            row = 0,
            col = 0,
            appKey = "com.top/Main",
        )

        val reconciled = PixelLayoutEngine.reconcileLayout(
            items = listOf(dockItem, topItem),
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )

        val movedDock = reconciled.first { it.id == "dock5" }
        assertTrue(movedDock.col in 0 until 4)

        val movedTop = reconciled.first { it.id == "top0" }
        assertTrue(movedTop.page > 0 || movedTop.row >= 1)
    }

    @Test
    fun `pruneInvalidItems removes uninstalled apps, missing folders, and orphaned widgets`() {
        val items = listOf(
            PixelGridItem(id = "a_ok", type = PixelItemType.APP, page = 0, row = 1, col = 0, appKey = "valid/App"),
            PixelGridItem(id = "a_dead", type = PixelItemType.APP, page = 0, row = 1, col = 1, appKey = "removed/App"),
            PixelGridItem(id = "f_ok", type = PixelItemType.FOLDER, page = 0, row = 1, col = 2, folderId = "f1"),
            PixelGridItem(id = "f_dead", type = PixelItemType.FOLDER, page = 0, row = 1, col = 3, folderId = "f99"),
            PixelGridItem(id = "w_ok", type = PixelItemType.WIDGET, page = 0, row = 2, col = 0, widgetId = 7),
            PixelGridItem(id = "w_dead", type = PixelItemType.WIDGET, page = 0, row = 3, col = 0, widgetId = 8),
        )

        val pruned = PixelLayoutEngine.pruneInvalidItems(
            items = items,
            validAppKeys = setOf("valid/App"),
            validFolderIds = setOf("f1"),
            validWidgetIds = setOf(7),
        )

        assertEquals(listOf("a_ok", "f_ok", "w_ok"), pruned.map { it.id })
    }

    @Test
    fun `computeWidgetSpan respects target cells and fallback sizes`() {
        assertEquals(3 to 2, PixelLayoutEngine.computeWidgetSpan(0, 0, 3, 2, cols = 4, rows = 5, atAGlanceEnabled = true))
        val clamped = PixelLayoutEngine.computeWidgetSpan(0, 0, 6, 8, cols = 4, rows = 5, atAGlanceEnabled = true)
        assertEquals(4 to 4, clamped)
    }

    @Test
    fun `addAppToWorkspace appends app without overlap`() {
        val initial = listOf(
            PixelGridItem(id = "a1", type = PixelItemType.APP, page = 0, row = 1, col = 0, appKey = "p/1"),
        )
        val updated = PixelLayoutEngine.addAppToWorkspace(
            items = initial,
            appKey = "p/2",
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertEquals(2, updated.size)
        val added = updated.last()
        assertEquals(0, added.page)
        assertEquals(1, added.row)
        assertEquals(1, added.col)
    }

    @Test
    fun `encode and decode preserve all layout item fields`() {
        val items = listOf(
            PixelGridItem(id = "1", type = PixelItemType.APP, page = -1, row = 0, col = 1, appKey = "a/B"),
            PixelGridItem(id = "2", type = PixelItemType.FOLDER, page = 0, row = 1, col = 2, folderId = "fld1"),
            PixelGridItem(id = "3", type = PixelItemType.WIDGET, page = 1, row = 0, col = 0, spanX = 4, spanY = 2, widgetId = 19),
        )

        val decoded = PixelLayoutEngine.decode(PixelLayoutEngine.encode(items))
        assertEquals(items, decoded)
        assertTrue(PixelLayoutEngine.decode("not json").isEmpty())
    }

    @Test
    fun `removePage deletes page items and shifts trailing pages down cleanly`() {
        val items = listOf(
            PixelGridItem(id = "dock", type = PixelItemType.APP, page = -1, row = 0, col = 0, appKey = "d/1"),
            PixelGridItem(id = "p0", type = PixelItemType.APP, page = 0, row = 1, col = 0, appKey = "p0/1"),
            PixelGridItem(id = "p1", type = PixelItemType.APP, page = 1, row = 0, col = 0, appKey = "p1/1"),
            PixelGridItem(id = "p2", type = PixelItemType.WIDGET, page = 2, row = 0, col = 0, spanX = 4, spanY = 2, widgetId = 5),
        )
        val after = PixelLayoutEngine.removePage(items, pageToRemove = 1)
        assertEquals(listOf("dock", "p0", "p2"), after.map { it.id })
        assertEquals(-1, after.first { it.id == "dock" }.page)
        assertEquals(0, after.first { it.id == "p0" }.page)
        assertEquals(1, after.first { it.id == "p2" }.page)
    }

    @Test
    fun `placeAppAt places app in free cell or dock and blocks occupied cell`() {
        val occupied = PixelGridItem(
            id = "a1",
            type = PixelItemType.APP,
            page = 0,
            row = 1,
            col = 1,
            appKey = "p/1",
        )
        val placed = PixelLayoutEngine.placeAppAt(
            items = listOf(occupied),
            appKey = "p/2",
            targetPage = 0,
            targetRow = 2,
            targetCol = 2,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(placed)
        assertEquals(2, placed!!.size)
        assertEquals("p/2", placed.last().appKey)

        val blocked = PixelLayoutEngine.placeAppAt(
            items = listOf(occupied),
            appKey = "p/2",
            targetPage = 0,
            targetRow = 1,
            targetCol = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNull(blocked)

        val dockPlaced = PixelLayoutEngine.placeAppAt(
            items = listOf(occupied),
            appKey = "p/3",
            targetPage = PixelLayoutEngine.DOCK_PAGE,
            targetRow = 0,
            targetCol = 0,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(dockPlaced)
        assertEquals(PixelLayoutEngine.DOCK_PAGE, dockPlaced!!.last().page)
        assertEquals(0, dockPlaced.last().col)
    }

    @Test
    fun `mergeAppsIntoFolder converts target app to folder and removes dragged workspace app`() {
        val target = PixelGridItem(id = "t1", type = PixelItemType.APP, page = 0, row = 1, col = 0, appKey = "app/A")
        val dragged = PixelGridItem(id = "d1", type = PixelItemType.APP, page = 0, row = 1, col = 1, appKey = "app/B")

        val merged = PixelLayoutEngine.mergeAppsIntoFolder(
            items = listOf(target, dragged),
            draggedItemId = "d1",
            draggedAppKey = "app/B",
            targetItemId = "t1",
            newFolderId = "px_test1",
        )
        assertNotNull(merged)
        assertEquals(listOf("app/A", "app/B"), merged!!.first)
        assertEquals(1, merged.second.size)
        val folderItem = merged.second.single()
        assertEquals(PixelItemType.FOLDER, folderItem.type)
        assertEquals("px_test1", folderItem.folderId)
        assertNull(folderItem.appKey)
    }

    @Test
    fun `mergeAppsIntoFolder works from drawer and blocks merging identical app key`() {
        val target = PixelGridItem(id = "t1", type = PixelItemType.APP, page = 0, row = 2, col = 1, appKey = "app/A")

        val selfMerge = PixelLayoutEngine.mergeAppsIntoFolder(
            items = listOf(target),
            draggedItemId = null,
            draggedAppKey = "app/A",
            targetItemId = "t1",
            newFolderId = "px_self",
        )
        assertNull(selfMerge)

        val drawerMerge = PixelLayoutEngine.mergeAppsIntoFolder(
            items = listOf(target),
            draggedItemId = null,
            draggedAppKey = "app/C",
            targetItemId = "t1",
            newFolderId = "px_drawer",
        )
        assertNotNull(drawerMerge)
        assertEquals(listOf("app/A", "app/C"), drawerMerge!!.first)
        assertEquals("px_drawer", drawerMerge.second.single().folderId)
    }

    @Test
    fun `addAppToFolderLayout appends unique app and removes source workspace item`() {
        val folder = Folder(id = "f1", name = "Social", apps = listOf("app/A", "app/B"))
        val folderItem = PixelGridItem(id = "fi", type = PixelItemType.FOLDER, page = 0, row = 1, col = 0, folderId = "f1")
        val dragged = PixelGridItem(id = "d1", type = PixelItemType.APP, page = 0, row = 2, col = 0, appKey = "app/C")

        val (updatedFolder, updatedLayout) = PixelLayoutEngine.addAppToFolderLayout(
            items = listOf(folderItem, dragged),
            draggedItemId = "d1",
            draggedAppKey = "app/C",
            folder = folder,
        )
        assertEquals(listOf("app/A", "app/B", "app/C"), updatedFolder.apps)
        assertEquals(listOf("fi"), updatedLayout.map { it.id })
    }

    @Test
    fun `removeAppFromFolderLayout collapses folder to single app when one remains`() {
        val folder = Folder(id = "f1", name = "Apps", apps = listOf("app/A", "app/B"))
        val folderItem = PixelGridItem(id = "fi", type = PixelItemType.FOLDER, page = 0, row = 1, col = 0, folderId = "f1")

        val (updatedFolder, updatedLayout) = PixelLayoutEngine.removeAppFromFolderLayout(
            items = listOf(folderItem),
            folder = folder,
            appKeyToRemove = "app/A",
        )
        assertNull(updatedFolder)
        val collapsed = updatedLayout.single()
        assertEquals(PixelItemType.APP, collapsed.type)
        assertEquals("app/B", collapsed.appKey)
        assertNull(collapsed.folderId)
    }

    @Test
    fun `stackWidgets combines widgets, persists roundtrip, reorders, and unstacks cleanly`() {
        val w1 = PixelGridItem(id = "w1", type = PixelItemType.WIDGET, page = 0, row = 1, col = 0, spanX = 4, spanY = 2, widgetId = 101)
        val w2 = PixelGridItem(id = "w2", type = PixelItemType.WIDGET, page = 0, row = 3, col = 0, spanX = 4, spanY = 2, widgetId = 202)

        val stacked = PixelLayoutEngine.stackWidgets(listOf(w1, w2), draggedItemId = "w2", targetItemId = "w1")
        assertNotNull(stacked)
        val stackItem = stacked!!.single()
        assertTrue(stackItem.isWidgetStack)
        assertEquals(listOf(101, 202), stackItem.allWidgetIds)
        assertEquals(1, stackItem.activeStackIndex)
        assertEquals(202, stackItem.activeWidgetId)

        // JSON encode/decode round-trip
        val decoded = PixelLayoutEngine.decode(PixelLayoutEngine.encode(stacked)).single()
        assertEquals(listOf(101, 202), decoded.allWidgetIds)
        assertEquals(1, decoded.activeStackIndex)
        assertEquals(202, decoded.activeWidgetId)

        // Reorder preserves active widget selection
        val reordered = PixelLayoutEngine.reorderWidgetStack(stacked, "w1", listOf(202, 101), activeWidgetId = 202).single()
        assertEquals(listOf(202, 101), reordered.allWidgetIds)
        assertEquals(0, reordered.activeStackIndex)

        // Unstack extracts widget onto free cell and unwraps remaining stack
        val unstacked = PixelLayoutEngine.unstackWidget(
            items = listOf(reordered),
            stackItemId = "w1",
            widgetIdToExtract = 202,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertEquals(2, unstacked.size)
        val originalSlot = unstacked.first { it.id == "w1" }
        assertFalse(originalSlot.isWidgetStack)
        assertEquals(101, originalSlot.widgetId)
        assertTrue(unstacked.any { it.id != "w1" && it.widgetId == 202 })
    }

    @Test
    fun `pruneInvalidItems keeps surviving widgets inside a stack`() {
        val stack = PixelGridItem(
            id = "s1",
            type = PixelItemType.WIDGET,
            page = 0,
            row = 1,
            col = 0,
            spanX = 4,
            spanY = 2,
            widgetId = 202,
            stackedWidgetIds = listOf(101, 202, 303),
            activeStackIndex = 1,
        )
        val prunedTwo = PixelLayoutEngine.pruneInvalidItems(
            items = listOf(stack),
            validAppKeys = emptySet(),
            validFolderIds = emptySet(),
            validWidgetIds = setOf(101, 303),
        ).single()
        assertEquals(listOf(101, 303), prunedTwo.allWidgetIds)
        assertTrue(prunedTwo.isWidgetStack)

        val prunedOne = PixelLayoutEngine.pruneInvalidItems(
            items = listOf(prunedTwo),
            validAppKeys = emptySet(),
            validFolderIds = emptySet(),
            validWidgetIds = setOf(303),
        ).single()
        assertFalse(prunedOne.isWidgetStack)
        assertEquals(303, prunedOne.widgetId)
    }

    @Test
    fun `resizeItem supports flexible folder resizing with inward edge auto-anchor`() {
        val cornerFolder = PixelGridItem(
            id = "f1",
            type = PixelItemType.FOLDER,
            page = 0,
            row = 4,
            col = 3,
            spanX = 1,
            spanY = 1,
            folderId = "folder_1",
        )
        val expanded = PixelLayoutEngine.resizeItem(
            items = listOf(cornerFolder),
            itemId = "f1",
            newRow = 4,
            newCol = 3,
            newSpanX = 2,
            newSpanY = 2,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
            autoAnchorInward = true,
        )
        assertNotNull(expanded)
        val updated = expanded!!.single()
        assertEquals(2, updated.spanX)
        assertEquals(2, updated.spanY)
        assertEquals(2, updated.col)
        assertEquals(3, updated.row)
    }

    @Test
    fun `folder drag reorder, indexed insert, drag-out to cell, and cross-folder transfer work cleanly`() {
        val folderA = Folder(id = "fA", name = "A", apps = listOf("app/1", "app/2", "app/3"))
        val folderB = Folder(id = "fB", name = "B", apps = listOf("app/4", "app/5"))
        val itemA = PixelGridItem(id = "iA", type = PixelItemType.FOLDER, page = 0, row = 1, col = 0, spanX = 2, spanY = 2, folderId = "fA")
        val itemB = PixelGridItem(id = "iB", type = PixelItemType.FOLDER, page = 0, row = 1, col = 2, folderId = "fB")

        // Reorder inside same folder
        val reorderedA = PixelLayoutEngine.reorderAppInFolder(folderA, "app/1", 2)
        assertEquals(listOf("app/2", "app/3", "app/1"), reorderedA.apps)

        // Move app out of folder A onto empty workspace cell
        val movedOut = PixelLayoutEngine.moveAppFromFolderToCell(
            items = listOf(itemA, itemB),
            sourceFolder = folderA,
            appKey = "app/2",
            targetPage = 0,
            targetRow = 3,
            targetCol = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(movedOut)
        assertEquals(listOf("app/1", "app/3"), movedOut!!.first!!.apps)
        assertTrue(movedOut.second.any { it.type == PixelItemType.APP && it.appKey == "app/2" && it.row == 3 && it.col == 1 })

        // Move app from 2-app folder B into folder A at index 1 -> collapses folder B to 1x1 app!
        val (newB, newA, layoutAfterTransfer) = PixelLayoutEngine.moveAppBetweenFolders(
            items = listOf(itemA, itemB),
            sourceFolder = folderB,
            appKey = "app/4",
            targetFolder = folderA,
            insertIndex = 1,
        )
        assertNull(newB)
        assertEquals(listOf("app/1", "app/4", "app/2", "app/3"), newA.apps)
        val collapsedB = layoutAfterTransfer.first { it.id == "iB" }
        assertEquals(PixelItemType.APP, collapsedB.type)
        assertEquals("app/5", collapsedB.appKey)
        assertEquals(1, collapsedB.spanX)
        assertEquals(1, collapsedB.spanY)
    }

    @Test
    fun `movable At a Glance frees row 0 when moved, resizes cleanly, and blocks dock`() {
        val initial = PixelLayoutEngine.ensureAtAGlanceItem(
            items = emptyList(),
            cols = 4,
            rows = 5,
            enabled = true,
        )
        val glance = initial.single()
        assertEquals(PixelItemType.AT_A_GLANCE, glance.type)
        assertEquals(0, glance.page)
        assertEquals(0, glance.row)
        assertEquals(0, glance.col)
        assertEquals(4, glance.spanX)
        assertEquals(1, glance.spanY)

        // Cannot drop At a Glance into Hotseat dock
        val dockMove = PixelLayoutEngine.moveItem(
            items = initial,
            itemId = glance.id,
            targetPage = PixelLayoutEngine.DOCK_PAGE,
            targetRow = 0,
            targetCol = 0,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNull(dockMove)

        // Move At a Glance to Page 0 Row 3
        val movedDown = PixelLayoutEngine.moveItem(
            items = initial,
            itemId = glance.id,
            targetPage = 0,
            targetRow = 3,
            targetCol = 0,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(movedDown)
        assertEquals(3, movedDown!!.single().row)

        // Now Row 0 on Page 0 is free for apps!
        val canPlaceOnRow0 = PixelLayoutEngine.canPlaceItem(
            items = movedDown,
            page = 0,
            row = 0,
            col = 0,
            spanX = 1,
            spanY = 1,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertTrue(canPlaceOnRow0)

        // Resize At a Glance to 2x2 (clamps min spanX to 2 and max spanY to 2)
        val resized = PixelLayoutEngine.resizeItem(
            items = movedDown,
            itemId = glance.id,
            newRow = 3,
            newCol = 0,
            newSpanX = 1,
            newSpanY = 4,
            cols = 4,
            rows = 5,
            atAGlanceEnabled = true,
        )
        assertNotNull(resized)
        val resizedGlance = resized!!.single()
        assertEquals(2, resizedGlance.spanX)
        assertEquals(2, resizedGlance.spanY)

        // Round-trip JSON encode/decode + prune preservation
        val decoded = PixelLayoutEngine.decode(PixelLayoutEngine.encode(resized))
        assertEquals(resized, decoded)
        val pruned = PixelLayoutEngine.pruneInvalidItems(
            items = decoded,
            validAppKeys = emptySet(),
            validFolderIds = emptySet(),
            validWidgetIds = emptySet(),
        )
        assertEquals(1, pruned.size)
        assertEquals(PixelItemType.AT_A_GLANCE, pruned.single().type)

        // Disabling At a Glance strips it from layout
        val disabled = PixelLayoutEngine.ensureAtAGlanceItem(
            items = pruned,
            cols = 4,
            rows = 5,
            enabled = false,
        )
        assertTrue(disabled.isEmpty())
    }
}
