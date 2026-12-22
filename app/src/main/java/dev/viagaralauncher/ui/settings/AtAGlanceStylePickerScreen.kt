// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AtAGlanceStyleDefinition
import dev.viagaralauncher.data.AtAGlanceStyleRepository
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.pixel.PixelAtAGlanceStylePreview
import kotlinx.coroutines.launch

/**
 * Minimalist picker screen for GitHub-hosted At a Glance styles with an interactive live
 * preview canvas and instant single-tap selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtAGlanceStylePickerScreen(
    selectedStyleId: String?,
    hapticsEnabled: Boolean,
    onSelectStyle: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    remember { AtAGlanceStyleRepository.ensureLocalLoaded(context); true }
    val styles by AtAGlanceStyleRepository.styles.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isRefreshing = true
        AtAGlanceStyleRepository.refreshCatalog(context, force = false)
        isRefreshing = false
    }

    val activeStyle = remember(selectedStyleId, styles) {
        AtAGlanceStyleRepository.resolveStyle(selectedStyleId, styles)
    }

    val sampleEvent = stringResource(R.string.pixel_at_a_glance_preview_event)
    val sampleTrack = stringResource(R.string.pixel_at_a_glance_preview_track)
    val sampleArtist = stringResource(R.string.pixel_at_a_glance_preview_artist)

    val previewBackdrop = remember(colorScheme.primary, colorScheme.surfaceContainerLowest) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF141821),
                Color(0xFF1E2634),
                Color(0xFF151923),
            ),
        )
    }

    Scaffold(
        containerColor = colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.pixel_at_a_glance_styles_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isRefreshing,
                        onClick = {
                            HapticUtil.tick(view, hapticsEnabled)
                            scope.launch {
                                isRefreshing = true
                                AtAGlanceStyleRepository.refreshCatalog(context, force = true)
                                isRefreshing = false
                            }
                        },
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.pixel_at_a_glance_styles_refresh),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.surface,
                    scrolledContainerColor = colorScheme.surfaceContainer,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Interactive Hero Preview Canvas
            item(key = "hero_preview") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(previewBackdrop)
                            .padding(horizontal = 22.dp, vertical = 26.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        PixelAtAGlanceStylePreview(
                            style = activeStyle,
                            contentColor = Color.White,
                            sampleEventTitle = sampleEvent,
                            sampleMediaTitle = sampleTrack,
                            sampleMediaArtist = sampleArtist,
                            interactive = true,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.pixel_at_a_glance_styles_swipe_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = activeStyle.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            item(key = "catalog_header") {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.pixel_at_a_glance_styles_catalog_label, styles.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(items = styles, key = { it.id }) { style ->
                val isSelected = style.id == activeStyle.id
                AtAGlanceStyleOptionCard(
                    style = style,
                    isSelected = isSelected,
                    previewBackdrop = previewBackdrop,
                    sampleEvent = sampleEvent,
                    sampleTrack = sampleTrack,
                    sampleArtist = sampleArtist,
                    onClick = {
                        HapticUtil.tick(view, hapticsEnabled)
                        onSelectStyle(style.id)
                    },
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AtAGlanceStyleOptionCard(
    style: AtAGlanceStyleDefinition,
    isSelected: Boolean,
    previewBackdrop: Brush,
    sampleEvent: String,
    sampleTrack: String,
    sampleArtist: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) colorScheme.primary else colorScheme.outlineVariant.copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = 160),
        label = "styleCardBorder",
    )
    val cardShape = RoundedCornerShape(20.dp)

    Surface(
        shape = cardShape,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(if (isSelected) 1.5.dp else 0.8.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Live miniature style stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(previewBackdrop)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                PixelAtAGlanceStylePreview(
                    style = style,
                    contentColor = Color.White,
                    sampleEventTitle = sampleEvent,
                    sampleMediaTitle = sampleTrack,
                    sampleMediaArtist = sampleArtist,
                    interactive = false,
                )
            }

            // Minimalist metadata footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (style.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = style.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isSelected) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
