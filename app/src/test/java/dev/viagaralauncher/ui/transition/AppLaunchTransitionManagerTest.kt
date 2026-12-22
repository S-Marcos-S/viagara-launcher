// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.transition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLaunchTransitionManagerTest {

    private val screenW = 1080
    private val screenH = 2400
    private val density = 3.0f
    private val navBarPx = 126

    @Test
    fun `resolves visible home icon on active page directly to icon bounds`() {
        val iconBounds = TransitionBounds(120, 900, 288, 1068)
        val targets = listOf(
            RegisteredIconTarget(
                targetId = "pixel_home_1",
                packageName = "com.spotify.music",
                componentKey = "com.spotify.music/.MainActivity",
                surface = TargetSurface.HOME_ICON,
                page = 0,
                bounds = iconBounds,
            ),
        )

        val resolved = AppLaunchTransitionManager.resolveExitTarget(
            packageName = "com.spotify.music",
            componentKey = "com.spotify.music/.MainActivity",
            activePage = 0,
            screenWidth = screenW,
            screenHeight = screenH,
            density = density,
            navBarHeightPx = navBarPx,
            targets = targets,
        )

        assertEquals(ReturnAnimationKind.TO_ICON, resolved.kind)
        assertEquals("pixel_home_1", resolved.targetId)
        assertEquals(iconBounds, resolved.bounds)
    }

    @Test
    fun `app on inactive home page closes to bottom of screen instead of off-page icon`() {
        val page1Bounds = TransitionBounds(120, 900, 288, 1068)
        val targets = listOf(
            RegisteredIconTarget(
                targetId = "pixel_home_page1",
                packageName = "com.spotify.music",
                componentKey = "com.spotify.music/.MainActivity",
                surface = TargetSurface.HOME_ICON,
                page = 1,
                bounds = page1Bounds,
            ),
        )

        val resolved = AppLaunchTransitionManager.resolveExitTarget(
            packageName = "com.spotify.music",
            componentKey = "com.spotify.music/.MainActivity",
            activePage = 0,
            screenWidth = screenW,
            screenHeight = screenH,
            density = density,
            navBarHeightPx = navBarPx,
            targets = targets,
        )

        assertEquals(ReturnAnimationKind.TO_BOTTOM, resolved.kind)
        assertNull(resolved.targetId)
        assertTrue(resolved.bounds.top > screenH * 0.72f)
        assertTrue(resolved.bounds.bottom < screenH * 0.96f)
        assertEquals(screenW / 2, (resolved.bounds.left + resolved.bounds.right) / 2)
    }

    @Test
    fun `dock icon matches regardless of active home page`() {
        val dockBounds = TransitionBounds(456, 2100, 624, 2268)
        val targets = listOf(
            RegisteredIconTarget(
                targetId = "pixel_dock_1",
                packageName = "com.whatsapp",
                componentKey = "com.whatsapp/.Main",
                surface = TargetSurface.DOCK,
                page = 0,
                bounds = dockBounds,
            ),
        )

        val resolved = AppLaunchTransitionManager.resolveExitTarget(
            packageName = "com.whatsapp",
            componentKey = "com.whatsapp/.Main",
            activePage = 2,
            screenWidth = screenW,
            screenHeight = screenH,
            density = density,
            navBarHeightPx = navBarPx,
            targets = targets,
        )

        assertEquals(ReturnAnimationKind.TO_ICON, resolved.kind)
        assertEquals("pixel_dock_1", resolved.targetId)
        assertEquals(dockBounds, resolved.bounds)
    }

    @Test
    fun `visible folder on active page catches app when no direct icon exists`() {
        val folderBounds = TransitionBounds(600, 1200, 768, 1368)
        val targets = listOf(
            RegisteredIconTarget(
                targetId = "pixel_folder_f1_app",
                packageName = "com.instagram.android",
                componentKey = "com.instagram.android/.Main",
                surface = TargetSurface.HOME_FOLDER,
                page = 0,
                bounds = folderBounds,
                alwaysVisible = false,
                folderContainerId = "pixel_folder_f1",
            ),
        )

        val resolved = AppLaunchTransitionManager.resolveExitTarget(
            packageName = "com.instagram.android",
            componentKey = null,
            activePage = 0,
            screenWidth = screenW,
            screenHeight = screenH,
            density = density,
            navBarHeightPx = navBarPx,
            targets = targets,
        )

        assertEquals(ReturnAnimationKind.TO_ICON, resolved.kind)
        assertEquals(TargetSurface.HOME_FOLDER, resolved.surface)
        assertEquals("pixel_folder_f1", resolved.folderContainerId)
        assertEquals(folderBounds, resolved.bounds)
    }

    @Test
    fun `direct icon takes priority over folder containing the same app`() {
        val directBounds = TransitionBounds(100, 400, 268, 568)
        val folderBounds = TransitionBounds(600, 1200, 768, 1368)
        val targets = listOf(
            RegisteredIconTarget(
                targetId = "folder_target",
                packageName = "com.telegram.messenger",
                surface = TargetSurface.HOME_FOLDER,
                page = 0,
                bounds = folderBounds,
            ),
            RegisteredIconTarget(
                targetId = "direct_target",
                packageName = "com.telegram.messenger",
                surface = TargetSurface.HOME_ICON,
                page = 0,
                bounds = directBounds,
            ),
        )

        val resolved = AppLaunchTransitionManager.resolveExitTarget(
            packageName = "com.telegram.messenger",
            componentKey = null,
            activePage = 0,
            screenWidth = screenW,
            screenHeight = screenH,
            density = density,
            navBarHeightPx = navBarPx,
            targets = targets,
        )

        assertEquals(ReturnAnimationKind.TO_ICON, resolved.kind)
        assertEquals("direct_target", resolved.targetId)
        assertEquals(directBounds, resolved.bounds)
    }

    @Test
    fun `unknown or drawer-only app closes cleanly toward bottom-center edge`() {
        val resolved = AppLaunchTransitionManager.resolveExitTarget(
            packageName = "com.random.drawer.app",
            componentKey = null,
            activePage = 0,
            screenWidth = screenW,
            screenHeight = screenH,
            density = density,
            navBarHeightPx = navBarPx,
            targets = emptyList(),
        )

        assertEquals(ReturnAnimationKind.TO_BOTTOM, resolved.kind)
        assertNull(resolved.targetId)
        assertTrue(resolved.bounds.intersectsScreen(screenW, screenH))
        assertTrue(resolved.bounds.top > screenH * 0.72f)
        assertTrue(resolved.bounds.bottom < screenH * 0.96f)
        assertEquals(screenW / 2, (resolved.bounds.left + resolved.bounds.right) / 2)
    }

    @Test
    fun `folder preview sub-bounds map first 4 apps to exact 2x2 quadrants`() {
        val folderIcon = TransitionBounds(100, 200, 300, 400)
        val q0 = AppLaunchTransitionManager.computeFolderPreviewSubBounds(folderIcon, memberIndex = 0)
        val q1 = AppLaunchTransitionManager.computeFolderPreviewSubBounds(folderIcon, memberIndex = 1)
        val q2 = AppLaunchTransitionManager.computeFolderPreviewSubBounds(folderIcon, memberIndex = 2)
        val q3 = AppLaunchTransitionManager.computeFolderPreviewSubBounds(folderIcon, memberIndex = 3)

        assertTrue(q0.right <= q1.left)
        assertEquals(q0.top, q1.top)
        assertTrue(q0.bottom <= q2.top)
        assertEquals(q0.left, q2.left)
        assertEquals(q1.left, q3.left)
        assertEquals(q2.top, q3.top)
        assertTrue(q0.left > folderIcon.left && q3.right < folderIcon.right)
    }

    @Test
    fun `folder preview sub-bounds map overflow apps and custom icons to inner center`() {
        val folderIcon = TransitionBounds(100, 200, 300, 400)
        val overflow = AppLaunchTransitionManager.computeFolderPreviewSubBounds(folderIcon, memberIndex = 5)
        val custom = AppLaunchTransitionManager.computeFolderPreviewSubBounds(
            folderIcon,
            memberIndex = 0,
            hasCustomIcon = true,
        )

        assertEquals(overflow, custom)
        assertEquals((folderIcon.left + folderIcon.right) / 2, (overflow.left + overflow.right) / 2)
        assertEquals((folderIcon.top + folderIcon.bottom) / 2, (overflow.top + overflow.bottom) / 2)
    }
}
