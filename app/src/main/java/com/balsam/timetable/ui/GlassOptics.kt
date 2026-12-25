package com.balsam.timetable.ui

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Captured scene before navigation/popup glass is composited. Never includes its own sampling surface. */
internal data class GlassBackdrop(val layer: GraphicsLayer, val windowOrigin: Offset)
internal val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/** Paint a rounded material once, below the foreground. No nested RenderNode clip/background
 * layers and no painting a translucent fill again after child layout changes the draw bounds. */
internal fun Modifier.paintGlassMaterial(
    shape: Shape,
    fill: Brush?,
    dark: Boolean,
    shade: Color,
    strong: Boolean = false,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply {
        when (outline) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
    // A light surface needs an optical edge that remains visible on light paper.
    // Dark appearance retains the accepted reflection.
    val haloWidth = minOf(size.minDimension * (if (dark) .24f else .20f),
        (if (dark) { if (strong) 13.dp else 9.dp } else { if (strong) 9.dp else 7.dp }).toPx())
    val hairline = (if (dark) 1.4.dp else 1.5.dp).toPx()
    val rim = if (dark) Brush.verticalGradient(
        0f to Color.White.copy(alpha = .72f),
        .23f to Color.White.copy(alpha = .44f),
        .48f to shade.copy(alpha = .31f),
        .77f to lerp(shade, Color.White, .60f).copy(alpha = .31f),
        1f to Color.White.copy(alpha = .55f),
    ) else Brush.verticalGradient(
        0f to shade.copy(alpha = .25f),
        .20f to shade.copy(alpha = .20f),
        .52f to shade.copy(alpha = .25f),
        .80f to shade.copy(alpha = .35f),
        1f to shade.copy(alpha = .46f),
    )
    val glow = if (dark) Brush.verticalGradient(
        0f to Color.White.copy(alpha = .21f),
        .48f to Color.White.copy(alpha = .10f),
        .80f to shade.copy(alpha = .16f),
        1f to Color.White.copy(alpha = .17f),
    ) else Brush.verticalGradient(
        0f to Color.White.copy(alpha = .68f),
        .30f to Color.White.copy(alpha = .34f),
        .58f to shade.copy(alpha = .11f),
        .82f to Color.White.copy(alpha = .27f),
        1f to Color.White.copy(alpha = .62f),
    )
    val innerOutline = if (dark) null else insetGlassOutline(outline, (if (strong) 1.55.dp else 1.15.dp).toPx())
    val highlight = Brush.verticalGradient(
        0f to Color.White.copy(alpha = .98f),
        .24f to Color.White.copy(alpha = .84f),
        .53f to Color.White.copy(alpha = .43f),
        .78f to Color.White.copy(alpha = .76f),
        1f to Color.White.copy(alpha = .91f),
    )
    val specWidth = (if (strong) 1.2.dp else .9.dp).toPx()
    onDrawWithContent {
        val foreground = { drawContent() }
        val edgePaint: DrawScope.() -> Unit = {
            if (dark) drawDarkGlassRim(outline, glow, rim, haloWidth, hairline)
            else drawLightGlassRim(outline, innerOutline, glow, rim, highlight, haloWidth, hairline, specWidth)
        }
        if (fill != null) {
            // Single direct paint pass beneath foreground: never restore hardware elevation.
            clipPath(path) {
                drawOutline(outline, fill)
                edgePaint()
                foreground()
            }
        } else {
            foreground()
            clipPath(path) { edgePaint() }
        }
    }
}

private fun insetGlassOutline(outline: Outline, inset: Float): Outline? {
    fun shrink(r: CornerRadius) = CornerRadius((r.x - inset).coerceAtLeast(0f), (r.y - inset).coerceAtLeast(0f))
    return when (outline) {
        is Outline.Rectangle -> {
            val r = outline.rect
            if (r.width <= 2 * inset || r.height <= 2 * inset) null
            else Outline.Rectangle(Rect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset))
        }
        is Outline.Rounded -> {
            val r = outline.roundRect
            if (r.width <= 2 * inset || r.height <= 2 * inset) null
            else Outline.Rounded(RoundRect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset,
                shrink(r.topLeftCornerRadius), shrink(r.topRightCornerRadius),
                shrink(r.bottomRightCornerRadius), shrink(r.bottomLeftCornerRadius)))
        }
        is Outline.Generic -> null
    }
}

private fun DrawScope.drawDarkGlassRim(outline: Outline, glow: Brush, rim: Brush, width: Float, hairline: Float) {
    if (width <= 0f) return
    for (i in 6 downTo 1) {
        drawOutline(outline, glow, alpha = .27f, style = Stroke(width * i / 6f))
    }
    drawOutline(outline, rim, alpha = .83f, style = Stroke(hairline))
}

/** Soft inner reflection + narrow specular band inside a shaded exterior break.
 * A broad white-to-colour face gradient is unnecessary. */
@Suppress("LongParameterList")
private fun DrawScope.drawLightGlassRim(
    outline: Outline, inner: Outline?, glow: Brush, rim: Brush, highlight: Brush,
    width: Float, hairline: Float, specWidth: Float,
) {
    if (width <= 0f) return
    for (i in 4 downTo 1) {
        drawOutline(outline, glow, alpha = .20f, style = Stroke(width * i / 4f))
    }
    if (inner != null) {
        drawOutline(inner, highlight, alpha = .92f, style = Stroke(specWidth))
    }
    drawOutline(outline, rim, alpha = .92f, style = Stroke(hairline))
}

/** Rim-only variant for Material's modal surface, which already owns its fill and content. */
internal fun Modifier.softGlassRim(
    shape: Shape,
    dark: Boolean,
    shade: Color,
    strong: Boolean = false,
): Modifier = paintGlassMaterial(shape, null, dark, shade, strong)

/**
 * Low-profile painted contact shadow rather than Android hardware elevation.
 * Translucent rounded RenderNodes with hardware elevation could expose a rectangular
 * lighter region under the separately drawn ink. This shadow is one actual rounded path
 * underneath the material and cannot punch through the foreground's layout bounds.
 */
internal fun Modifier.glassContactShadow(shape: Shape, dark: Boolean, depth: Dp): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val band = minOf(size.minDimension * .24f, (depth * 1.7f).toPx())
    val offset = (depth * .36f).toPx()
    onDrawBehind {
        if (band > 0f) {
            translate(top = offset) {
                for (i in 5 downTo 1) {
                    drawOutline(outline, Color.Black.copy(alpha = if (dark) .034f else .014f),
                        style = Stroke(band * i / 5f))
                }
                drawOutline(outline, Color.Black.copy(alpha = if (dark) .15f else .042f))
            }
        }
    }
}

@Composable
internal fun GlassBackdropLayer(
    modifier: Modifier,
    source: GlassBackdrop,
    sampleOrigin: Offset,
    radius: Dp,
) {
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val fallback = remember(density.density) {
        val b = with(density) { 8.dp.toPx() }
        BlurEffect(b, b, TileMode.Clamp)
    }
    val optic = remember(density.density, radius, dark) {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                RoundedGlassLens(
                    with(density) { radius.toPx() },
                    with(density) { (if (dark) 18.dp else 8.5.dp).toPx() },
                    with(density) { (if (dark) 10.dp else 3.8.dp).toPx() },
                    with(density) { 5.5.dp.toPx() },
                )
            }.onFailure { android.util.Log.w("TimetableGlass", "GPU lens unavailable; retaining backdrop blur", it) }
                .getOrNull()
        } else null
    }
    Box(modifier.graphicsLayer {
        renderEffect = if (Build.VERSION.SDK_INT >= 33) optic?.effect(size) ?: fallback else fallback
    }.drawWithContent {
        withTransform({ translate(-sampleOrigin.x, -sampleOrigin.y) }) { drawLayer(source.layer) }
    })
}

/**
 * API 33+: a real GPU refraction pass. The input is the captured UI underneath the glass,
 * preblurred lightly so colored shapes remain visible. Near the rounded edge the sample location
 * moves along the normal, while the centre remains stable. It does not blur labels/icons drawn later.
 */
@RequiresApi(33)
internal class RoundedGlassLens(
    private val cornerPx: Float,
    private val depthPx: Float,
    private val bendPx: Float,
    blurPx: Float,
) {
    private val shader = android.graphics.RuntimeShader(LENS_SHADER)
    private val blur = android.graphics.RenderEffect.createBlurEffect(
        blurPx, blurPx, android.graphics.Shader.TileMode.CLAMP,
    )
    private var previous: Size = Size.Zero
    private var cached: RenderEffect? = null
    private var failed = false

    fun effect(size: Size): RenderEffect? {
        if (failed || size.width <= 0f || size.height <= 0f) return null
        if (size == previous && cached != null) return cached
        return runCatching {
            shader.setFloatUniform("extent", size.width, size.height)
            shader.setFloatUniform("corner", cornerPx.coerceAtMost(size.minDimension / 2f))
            shader.setFloatUniform("rimDepth", depthPx)
            shader.setFloatUniform("bending", bendPx)
            val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
            val combined = android.graphics.RenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()
            if (cached == null) android.util.Log.d("TimetableGlass", "RuntimeShader backdrop lens enabled")
            previous = size
            cached = combined
            combined
        }.getOrElse {
            failed = true
            android.util.Log.w("TimetableGlass", "Backdrop refraction failed; falling back to blur", it)
            null
        }
    }
}

private const val LENS_SHADER = """
    uniform shader backdrop;
    uniform float2 extent;
    uniform float corner;
    uniform float rimDepth;
    uniform float bending;

    half4 main(float2 p) {
        float2 halfSize = extent * 0.5;
        float r = min(corner, min(halfSize.x, halfSize.y));
        float2 q = abs(p - halfSize) - (halfSize - r);
        float distance = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        float strength = 1.0 - smoothstep(0.0, rimDepth, max(-distance, 0.0));
        float2 edgeVector = p - clamp(p, float2(r), extent - float2(r));
        float2 normal = edgeVector / max(length(edgeVector), 0.001);
        float2 samplePoint = clamp(p - normal * (bending * strength * strength),
                                   float2(0.5), extent - float2(0.5));
        return backdrop.eval(samplePoint);
    }
"""
