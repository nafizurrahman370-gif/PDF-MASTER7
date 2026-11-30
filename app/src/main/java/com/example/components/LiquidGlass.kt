package com.example.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanTertiary
import com.example.ui.theme.VioletSecondary
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Subtle animated ambient gradient mesh rendered behind all screens so translucent
 * Liquid Glass cards have luminous color depth to refract at 120 FPS.
 */
@Composable
fun LiquidGlassAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val isDark = bgColor.luminance() < 0.35f

    val infiniteTransition = rememberInfiniteTransition(label = "liquid_ambient_mesh")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_phase"
    )

    val cobaltAlpha = if (isDark) 0.22f else 0.14f
    val violetAlpha = if (isDark) 0.20f else 0.13f
    val cyanAlpha = if (isDark) 0.16f else 0.11f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h).coerceAtLeast(1f)

            val orb1Center = Offset(
                x = w * (0.18f + 0.10f * cos(phase)),
                y = h * (0.12f + 0.06f * sin(phase))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CobaltPrimary.copy(alpha = cobaltAlpha),
                        Color.Transparent
                    ),
                    center = orb1Center,
                    radius = minDim * 0.78f
                ),
                radius = minDim * 0.78f,
                center = orb1Center
            )

            val orb2Center = Offset(
                x = w * (0.85f + 0.08f * sin(phase * 0.85f)),
                y = h * (0.36f + 0.09f * cos(phase * 0.85f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        VioletSecondary.copy(alpha = violetAlpha),
                        Color.Transparent
                    ),
                    center = orb2Center,
                    radius = minDim * 0.72f
                ),
                radius = minDim * 0.72f,
                center = orb2Center
            )

            val orb3Center = Offset(
                x = w * (0.35f + 0.14f * cos(phase * 0.7f + 1.4f)),
                y = h * (0.84f + 0.06f * sin(phase * 0.7f + 1.4f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CyanTertiary.copy(alpha = cyanAlpha),
                        Color.Transparent
                    ),
                    center = orb3Center,
                    radius = minDim * 0.68f
                ),
                radius = minDim * 0.68f,
                center = orb3Center
            )
        }

        content()
    }
}

/**
 * Reusable Liquid Glass card with frosted translucency, specular top-left highlight,
 * refractive gradient rim border, and smooth 120 FPS spring press physics.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    accentTint: Color = MaterialTheme.colorScheme.primary,
    glassAlpha: Float? = null,
    borderWidth: Dp = 1.2.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquid_glass_press_scale"
    )

    val effectiveAlpha = glassAlpha ?: if (isDark) 0.66f else 0.78f
    val baseGlass = MaterialTheme.colorScheme.surface.copy(alpha = effectiveAlpha)

    val specularFill = remember(isDark, baseGlass, accentTint) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.12f),
                    baseGlass,
                    accentTint.copy(alpha = 0.09f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.92f),
                    baseGlass,
                    accentTint.copy(alpha = 0.07f)
                )
            }
        )
    }

    val refractiveBorder = remember(isDark, accentTint) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.32f),
                    accentTint.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.10f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.95f),
                    accentTint.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.55f)
                )
            }
        )
    }

    val interactiveModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true, color = accentTint.copy(alpha = 0.25f)),
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(baseGlass)
            .background(specularFill)
            .border(
                border = BorderStroke(borderWidth, refractiveBorder),
                shape = shape
            )
            .then(interactiveModifier),
        content = content
    )
}

/**
 * Circular Liquid Glass icon button with specular rim and spring press bounce.
 */
@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    accentTint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "liquid_circle_scale"
    )

    val fill = if (isDark) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)
    } else {
        Color.White.copy(alpha = 0.80f)
    }

    val rimBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.32f), accentTint.copy(alpha = 0.30f))
        } else {
            listOf(Color.White, accentTint.copy(alpha = 0.32f))
        }
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.10f else 0.45f),
                        accentTint.copy(alpha = 0.08f)
                    )
                )
            )
            .border(BorderStroke(1.dp, rimBrush), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentTint.copy(alpha = 0.25f)),
                onClick = onClick
            ),
        content = content
    )
}

/**
 * Adds a subtle, GPU-accelerated diagonal liquid light sheen sweep across hero/featured cards.
 */
@Composable
fun Modifier.liquidGlassShimmer(
    shimmerColor: Color = Color.White,
    durationMillis: Int = 4600
): Modifier {
    val infinite = rememberInfiniteTransition(label = "liquid_shimmer")
    val progress by infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )

    return this.drawWithContent {
        drawContent()
        val width = size.width
        val height = size.height
        if (width > 0f && height > 0f) {
            val startX = width * progress
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        shimmerColor.copy(alpha = 0.14f),
                        shimmerColor.copy(alpha = 0.24f),
                        shimmerColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    start = Offset(startX - width * 0.28f, 0f),
                    end = Offset(startX + width * 0.28f, height)
                )
            )
        }
    }
}

/**
 * Smooth 120 FPS spring entrance reveal using GPU graphicsLayer transforms (zero layout thrash).
 */
@Composable
fun LiquidSpringEntrance(
    delayMillis: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    var visible by remember { mutableStateOf(delayMillis == 0) }
    LaunchedEffect(delayMillis) {
        if (delayMillis > 0) {
            delay(delayMillis.toLong())
        }
        visible = true
    }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "entrance_alpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 22f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "entrance_offset"
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.97f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "entrance_scale"
    )

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = offsetY
            this.scaleX = scale
            this.scaleY = scale
        },
        content = content
    )
}

/**
 * Frosted Liquid Glass pill container for floating badges & status tags.
 */
@Composable
fun LiquidGlassPill(
    accentTint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isDark) {
            accentTint.copy(alpha = 0.22f)
        } else {
            Color.White.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.35f else 0.95f),
                    accentTint.copy(alpha = 0.38f)
                )
            )
        ),
        modifier = modifier,
        content = content
    )
}
