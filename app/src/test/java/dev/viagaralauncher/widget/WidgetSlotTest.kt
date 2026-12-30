// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSlotTest {

    @Test
    fun `horizontal flicks advance by at most one page and clamp at boundaries`() {
        assertEquals(
            1,
            computeHorizontalWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.08f, velocityX = -700f),
        )
        assertEquals(
            2,
            computeHorizontalWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = 0.12f, velocityX = -1100f),
        )
        assertEquals(
            2,
            computeHorizontalWidgetStackTargetPage(startPage = 2, pageCount = 3, currentOffset = 0.0f, velocityX = -900f),
        )
        assertEquals(
            0,
            computeHorizontalWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.10f, velocityX = 800f),
        )
        assertEquals(
            0,
            computeHorizontalWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.0f, velocityX = 800f),
        )
    }

    @Test
    fun `mid-drag direction reversal flick snaps back to start page`() {
        // Dragged left toward page 2 (offset > +0.15), then flicked right to cancel
        assertEquals(
            1,
            computeHorizontalWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = 0.30f, velocityX = 650f),
        )
        // Dragged right toward page 0 (offset < -0.15), then flicked left to cancel
        assertEquals(
            1,
            computeHorizontalWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.30f, velocityX = -650f),
        )
    }

    @Test
    fun `slow horizontal drag past 22 percent threshold advances while short drag settles back`() {
        assertEquals(
            1,
            computeHorizontalWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.25f, velocityX = 0f),
        )
        assertEquals(
            0,
            computeHorizontalWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.15f, velocityX = 0f),
        )
        assertEquals(
            0,
            computeHorizontalWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.25f, velocityX = 0f),
        )
        assertEquals(
            1,
            computeHorizontalWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.12f, velocityX = 0f),
        )
    }

    @Test
    fun `single or empty widget list always resolves to page zero`() {
        assertEquals(
            0,
            computeHorizontalWidgetStackTargetPage(startPage = 0, pageCount = 1, currentOffset = 0.4f, velocityX = -900f),
        )
        assertEquals(
            0,
            computeHorizontalWidgetStackTargetPage(startPage = 0, pageCount = 0, currentOffset = 0f, velocityX = 0f),
        )
    }
}
