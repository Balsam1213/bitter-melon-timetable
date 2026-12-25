package com.balsam.timetable.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.unit.dp

val LocalDockSpace = compositionLocalOf { 0.dp }

/**
 * Light passes through a tinted body; the rim is a graded inner reflection, not a flat stroke.
 * Actual backdrop sampling is added separately wherever a floating surface overlaps the scene.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(18.dp),
    tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    emphasized: Boolean = false,
    opacity: Float = if (emphasized) .86f else .72f,
): Modifier {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < .5f
    val fill = if (dark) {
        val base = lerp(c.surface, tint, if (emphasized) .92f else .78f)
        val top = lerp(base, Color.White, .13f)
        val center = lerp(base, c.surface, if (emphasized) .02f else .10f)
        val bottom = lerp(base, c.primary, if (emphasized) .12f else .065f)
        Brush.verticalGradient(listOf(top, center, bottom).map { it.copy(alpha = opacity) })
    } else {
        // A+B demo: pale, transmissive centre. Colour comes from the scene and tint,
        // not a white-to-colour gradient suggesting a domed button.
        val neutral = lerp(Color.White, c.surface, .16f)
        val colored = tint != c.surfaceContainerHigh
        val body = if (colored) lerp(tint, c.primary, if (emphasized) .16f else .10f) else tint
        val share = if (colored) .94f else .56f
        val base = lerp(neutral, body, share).copy(alpha = opacity)
        Brush.verticalGradient(listOf(base, base))
    }
    val shade = lerp(c.outline, c.primary, .22f)
    return this.paintGlassMaterial(shape, fill, dark, shade, emphasized)
}

/** The approved frosted demo's soft ambient colour field, behind timetable content only.
 * Dark mode deliberately retains its established solid backdrop. */
@Composable
internal fun Modifier.frostedPageBackdrop(): Modifier {
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < .5f
    return this.drawWithCache {
        val reach = maxOf(size.width * 1.04f, size.height * .58f)
        val bloom = Brush.radialGradient(listOf(c.primary.copy(alpha = .14f), Color.Transparent),
            center = Offset(size.width, 0f), radius = maxOf(1f, reach))
        val reflection = Brush.radialGradient(
            listOf(Color(0xFF8A9BF2).copy(alpha = .095f), Color.Transparent),
            center = Offset(0f, size.height * .68f), radius = maxOf(1f, reach),
        )
        onDrawBehind {
            drawRect(c.background)
            if (!dark) {
                drawRect(bloom)
                drawRect(reflection)
            }
        }
    }
}

/**
 * Ordered above scroll content. The upper area protects status icons/toolbar text while the
 * lower edge loses opacity gradually, allowing underlying rows to softly emerge.
 */
@Composable
internal fun ScrollGlassTopBar(content: @Composable () -> Unit) {
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to bg.copy(alpha = .96f),
            .23f to bg.copy(alpha = .92f),
            .52f to bg.copy(alpha = .87f),
            .78f to bg.copy(alpha = .66f),
            1f to bg.copy(alpha = .12f),
        )))
        content()
    }
}

@Composable
fun GlassFab(
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    val restingTint = colors.primaryContainer
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint by animateColorAsState(
        if (pressed) lerp(restingTint, colors.primary, .12f) else restingTint,
        tween(120), label = "fabPress",
    )
    // Paint the body as an independent sibling behind the ink. A hardware-elevated translucent
    // surface produced a rectangular color patch under the foreground even while idle; the
    // painted contact shadow and material now share only the rounded body, never its text.
    Box(
        modifier.heightIn(min = 56.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag("glass-fab"),
    ) {
        Box(
            Modifier.matchParentSize().glassContactShadow(shape, dark, if (dark) 6.dp else 1.8.dp)
                .glassSurface(shape, tint, emphasized = true, opacity = .82f),
        )
        Row(
            Modifier.align(Alignment.Center).heightIn(min = 56.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.onPrimaryContainer) {
                icon()
                Spacer(Modifier.width(9.dp))
                text()
            }
        }
    }
}

fun Modifier.fadingScroll(scroll: ScrollState, topFade: Dp = 44.dp, bottomFade: Dp = 38.dp): Modifier =
    fadingEdges(scroll, topFade, bottomFade).verticalScroll(scroll)

fun Modifier.fadingEdges(
    scroll: ScrollableState,
    topFade: Dp = 44.dp,
    bottomFade: Dp = 38.dp,
): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    if (size.height > 1f) {
        val top = topFade.toPx().coerceIn(1f, maxOf(1f, size.height * .4f))
        val bottom = bottomFade.toPx().coerceIn(1f, maxOf(1f, size.height * .4f))
        if (scroll.canScrollBackward) drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, .16f to Color.Black.copy(alpha = .06f),
                .42f to Color.Black.copy(alpha = .38f), .73f to Color.Black.copy(alpha = .82f),
                1f to Color.Black, endY = top,
            ),
            blendMode = BlendMode.DstIn,
        )
        if (scroll.canScrollForward) drawRect(
            Brush.verticalGradient(
                0f to Color.Black, .27f to Color.Black.copy(alpha = .82f),
                .58f to Color.Black.copy(alpha = .38f), .84f to Color.Black.copy(alpha = .06f),
                1f to Color.Transparent, startY = size.height - bottom, endY = size.height,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
}

@Composable
fun GlassRoot(selected: Int, choose: (Int) -> Unit, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val sampleBackdrop = Build.VERSION.SDK_INT >= 31 && androidx.compose.ui.platform.LocalView.current.isHardwareAccelerated
    var origin by remember { mutableStateOf(Offset.Zero) }
    val colors = MaterialTheme.colorScheme
    val gap = if (selected >= 0) 90.dp else 0.dp
    val backdrop = if (sampleBackdrop) GlassBackdrop(layer, origin) else null
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val screenHeight = maxHeight
        CompositionLocalProvider(LocalDockSpace provides gap, LocalGlassBackdrop provides backdrop) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }.drawWithContent {
                if (sampleBackdrop) {
                    layer.record {
                        drawRect(colors.background)
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(layer)
                } else drawContent()
            }) { content() }
        }
        if (selected < 0) return@BoxWithConstraints
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 10.dp
        val width = (maxWidth - 32.dp).coerceAtMost(480.dp)
        val dark = colors.background.luminance() < .5f
        val slotWidth = (width - 12.dp) / 4
        val x by animateDpAsState(slotWidth * selected,
            tween(TAB_TRANSITION_MS, easing = GlassSelectionEasing), label = "tab")
        val captureLeft = (maxWidth - width) / 2
        val sampleOrigin = with(density) {
            Offset(captureLeft.toPx(), (screenHeight - bottom - 70.dp).toPx())
        }
        val dockShape = CircleShape
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)
                .width(width).height(70.dp).glassContactShadow(dockShape, dark, if (dark) 7.dp else 2.dp).clip(dockShape),
        ) {
            if (backdrop != null) GlassBackdropLayer(
                Modifier.matchParentSize(), backdrop, sampleOrigin, 35.dp,
            )
            Box(Modifier.matchParentSize().glassSurface(dockShape, colors.surfaceContainerHigh,
                emphasized = true, opacity = if (sampleBackdrop) { if (dark) .50f else .49f } else .87f))
            Box(
                Modifier.padding(6.dp).offset { IntOffset(x.roundToPx(), 0) }.width(slotWidth).fillMaxHeight()
                    .testTag("dock-indicator")
                    .glassSurface(dockShape,
                        colors.primaryContainer,
                        emphasized = true, opacity = if (sampleBackdrop) .83f else .95f),
            )
            Row(Modifier.matchParentSize().padding(6.dp)) {
                val icons = listOf(Icons.Default.DateRange, Icons.AutoMirrored.Filled.List, Icons.Default.Add, Icons.Default.Settings)
                listOf("课表", "学期", "导入", "设置").forEachIndexed { index, title ->
                    val active = index == selected
                    val ink by animateColorAsState(if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        tween(TAB_TRANSITION_MS, easing = GlassSelectionEasing), label = "dockInk")
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .testTag("tab-${index}").selectable(active, role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() }, indication = null,
                            ) { choose(index) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(icons[index], null, Modifier.testTag("dock-icon-$index"), tint = ink)
                        Text(title, style = MaterialTheme.typography.labelMedium, color = ink)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val windowManager = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.view.WindowManager::class.java)
    val blur = Build.VERSION.SDK_INT >= 31 && windowManager?.isCrossWindowBlurEnabled == true
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = sheetState,
        contentColor = colors.onSurface,
        properties = androidx.compose.material3.ModalBottomSheetProperties(
            isAppearanceLightStatusBars = colors.surface.luminance() >= .5f,
            isAppearanceLightNavigationBars = colors.surface.luminance() >= .5f,
        ),
        containerColor = colors.surfaceContainerLow.copy(alpha = if (blur) .69f else .91f),
        // Do not decorate the modal's measuring/offset layer: its bounds can
        // reach the status bar or IME and are not the visible sheet's contour.
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(view, blur) {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            if (Build.VERSION.SDK_INT >= 31 && window?.windowManager?.isCrossWindowBlurEnabled == true) {
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 32 }
            }
            onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND) }
        }
        content()
    }
}

/** A glass overlay with edge-to-edge actionable rows, without DropdownMenu's blind padding. */
@Composable
internal fun GlassMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!expanded) return
    val density = LocalDensity.current
    val inset = with(density) { 8.dp.roundToPx() }
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } -
        safeInsets.calculateTopPadding() - safeInsets.calculateBottomPadding() - 16.dp
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val backdrop = LocalGlassBackdrop.current
    var position by remember { mutableStateOf<IntOffset?>(null) }
    val provider = remember(inset) { MenuAnchorPosition(inset) { position = it } }
    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Box(Modifier.glassContactShadow(shape, c.surface.luminance() < .5f,
            if (c.surface.luminance() < .5f) 8.dp else 2.4.dp).clip(shape)) {
            val pos = position
            if (backdrop != null && pos != null) {
                GlassBackdropLayer(
                    Modifier.matchParentSize(), backdrop,
                    Offset(pos.x.toFloat(), pos.y.toFloat()) - backdrop.windowOrigin, 22.dp,
                )
            }
            Column(
                Modifier.widthIn(min = 168.dp, max = 296.dp).width(IntrinsicSize.Max).heightIn(max = height.coerceAtLeast(96.dp))
                    .glassSurface(shape, c.surfaceContainerHigh, emphasized = true,
                        opacity = if (backdrop != null && pos != null) .59f else .85f)
                    .semantics { isTraversalGroup = true }.testTag("glass-menu")
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

internal class MenuAnchorPosition(private val edge: Int, private val moved: (IntOffset) -> Unit = {}) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val preferredX = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width
            else anchorBounds.left
        val maxX = (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge)
        val maxY = (windowSize.height - popupContentSize.height - edge).coerceAtLeast(edge)
        val under = anchorBounds.bottom
        val above = anchorBounds.top - popupContentSize.height
        val y = if (under <= maxY) under else if (above >= edge) above else under.coerceIn(edge, maxY)
        return IntOffset(preferredX.coerceIn(edge, maxX), y.coerceIn(edge, maxY)).also(moved)
    }
}
