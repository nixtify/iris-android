/* Adapted from Orion Store, RookieEnough and contributors, GPL-3.0.
 * Source: e561e91e9409d9d9b437ab7acf919cd115769d7e, ui/Common.kt (springClick, focusRing, reveal, GroupItem, CtaButton,
 * MorphShape, MorphBlob, SectionTitle, EmptyState, TonalIcon).
 * Iris changes: local haptics, three motion levels (IrisMotion), explicit enabled/selection state.
 * See docs/ORION_UI.md and assets/licenses/Orion-Store-GPL-3.0.txt.
 */
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.anisync.android.presentation.components.orion

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import app.iris.ui.motion.IrisMotion

/** Squash-on-press with an expressive spatial spring, plus ripple, clipped to [shape]. */
@Composable
fun Modifier.orionSpringClick(shape: Shape = RoundedCornerShape(20.dp), onLongClick: (() -> Unit)? = null, src: MutableInteractionSource = remember { MutableInteractionSource() }, onClick: () -> Unit): Modifier {
    val pressed by src.collectIsPressedAsState(); val haptic = LocalHapticFeedback.current
    val focused by src.collectIsFocusedAsState()
    // D-pad and keyboard focus (TV remotes) lifts the card a little; touch never focuses, so phones never see it
    // Without movement the ripple and the ring alone answer the finger.
    val k by animateFloatAsState(if (!IrisMotion.level.moves) 1f else if (pressed) .94f else if (focused) 1.04f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    // Every card and tile in the app routes through here, so this is the one place that gives taps their tick.
    return graphicsLayer { scaleX = k; scaleY = k }.orionFocusRing(src, shape).clip(shape).combinedClickable(src, ripple(), onLongClick = onLongClick, onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() })
}

/** A primary ring around whatever has D-pad or keyboard focus, so a TV remote always shows where it is. */
@Composable
fun Modifier.orionFocusRing(src: androidx.compose.foundation.interaction.InteractionSource, shape: Shape): Modifier {
    val focused by src.collectIsFocusedAsState()
    val w by animateDpAsState(if (focused) 3.dp else 0.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "ring")
    return if (w > 0.dp) border(w, MaterialTheme.colorScheme.primary, shape) else this
}

/** Rise-and-fade entrance for the first screenful, once per item (survives lazy recycling), staggered by [index]; without
 *  movement a plain fade, all at once.
 *  Items further down appear as-is, so flinging never shows rows sliding in. Where an item stands when it first appears decides:
 *  one that moves up later, because another was deleted, is on screen already and stays there. */
@Composable
fun Modifier.orionReveal(index: Int = 0, enabled: Boolean = true): Modifier {
    var done by rememberSaveable { mutableStateOf(index > 8 || !enabled) }
    if (done) return this
    val moves = IrisMotion.level.moves
    val p = remember { Animatable(0f) }
    val spec = IrisMotion.moveOrFade(MaterialTheme.motionScheme.slowSpatialSpec<Float>())
    LaunchedEffect(Unit) { if (moves) kotlinx.coroutines.delay(index.coerceIn(0, 8) * 45L); p.animateTo(1f, spec); done = true }
    return graphicsLayer { alpha = p.value.coerceIn(0f, 1f); translationY = if (moves) (1f - p.value) * 28.dp.toPx() else 0f }
}

/** Segmented list corners: 20dp outer, 4dp inner; a selected row morphs fully round. [gap] is 0 where something around the row keeps the 2dp to the next. */
@Composable
fun OrionGroupItem(i: Int, n: Int, modifier: Modifier = Modifier, selected: Boolean = false, onClick: (() -> Unit)? = null, gap: Dp = 2.dp, content: @Composable () -> Unit) {
    val spec = IrisMotion.moveOrFade(MaterialTheme.motionScheme.fastSpatialSpec<Dp>())
    val top by animateDpAsState(if (i == 0 || selected) 20.dp else 4.dp, spec, label = "gt")
    val bottom by animateDpAsState(if (i == n - 1 || selected) 20.dp else 4.dp, spec, label = "gb")
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    val color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val m = modifier.fillMaxWidth().padding(bottom = gap)
    if (onClick != null) Surface(onClick, m, shape = shape, color = color) { content() } else Surface(m, shape = shape, color = color) { content() }
}

/** Medium (56dp) M3E button: the screen's completion action. */
@Composable
fun OrionCtaButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, tonal: Boolean = false, loading: Boolean = false) {
    val h = ButtonDefaults.MediumContainerHeight
    val content: @Composable RowScope.() -> Unit = {
        if (loading) LoadingIndicator(Modifier.size(ButtonDefaults.iconSizeFor(h) + 8.dp), color = LocalContentColor.current)
        else icon?.let { Icon(it, null, Modifier.size(ButtonDefaults.iconSizeFor(h))) }
        if (loading || icon != null) Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
        Text(text, style = ButtonDefaults.textStyleFor(h), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val m = modifier.fillMaxWidth().heightIn(min = h)
    if (tonal) FilledTonalButton(onClick, modifier = m, enabled = enabled && !loading, shapes = ButtonDefaults.shapesFor(h), contentPadding = ButtonDefaults.contentPaddingFor(h), content = content)
    else Button(onClick, modifier = m, enabled = enabled && !loading, shapes = ButtonDefaults.shapesFor(h), contentPadding = ButtonDefaults.contentPaddingFor(h), content = content)
}

/** Live morph between two normalized MaterialShapes polygons. */
class OrionMorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = morph.toPath(progress); p.transform(android.graphics.Matrix().apply { setScale(size.width, size.height) })
        return Outline.Generic(p.asComposePath())
    }
}

/** Hero blob: morphs to shapes[index] with the slow spatial spring and a quarter turn, or fades over to it without movement. */
@Composable
fun OrionMorphBlob(shapes: List<RoundedPolygon>, index: Int, size: Dp, color: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (!IrisMotion.level.moves) return Box(modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.animation.Crossfade(index % shapes.size, Modifier.matchParentSize(), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "blob") { shown ->
            Box(Modifier.fillMaxSize().background(color, shapes[shown].toShape()))
        }
        content()
    }
    var from by remember { mutableIntStateOf(index) }; var to by remember { mutableIntStateOf(index) }
    val prog = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(index) { if (index != to) { from = to; to = index; prog.snapTo(0f); prog.animateTo(1f, spec) } }
    val morph = remember(from, to) { Morph(shapes[from % shapes.size], shapes[to % shapes.size]) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = (to + prog.value - 1) * 90f }.background(color, OrionMorphShape(morph, prog.value)))
        content()
    }
}

/** Section heading with an optional trailing action. Orion ui/Common.kt SectionTitle; Iris passes the action as a slot only. */
@Composable
fun OrionSectionTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, action: (@Composable () -> Unit)? = null) =
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        action?.invoke()
    }

/** Orion ui/Common.kt EmptyState: a Material polygon behind the icon, the title and one optional line below. */
@Composable
fun OrionEmptyState(icon: ImageVector, title: String, modifier: Modifier = Modifier, body: String? = null) =
    Column(modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) }
    }

/** Orion ui/Common.kt TonalIcon: the 40dp circle that leads a row, here in the theme's own tonal pair. */
@Composable
fun OrionTonalIcon(icon: ImageVector, modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.secondaryContainer, content: Color = MaterialTheme.colorScheme.onSecondaryContainer, shape: Shape = androidx.compose.foundation.shape.CircleShape) {
    Box(modifier.size(40.dp).background(container, shape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = content) }
}

/** Adapted from Orion ui/AiChat.kt Entrance at e561e91, GPL-3.0. Freshness is owned by Iris' line. */
@Composable
fun OrionMessageEntrance(user: Boolean, animate: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val moves = IrisMotion.level.moves
    val k = remember { Animatable(if (animate) 0f else 1f) }
    val spec = IrisMotion.moveOrFade(MaterialTheme.motionScheme.defaultSpatialSpec<Float>())
    LaunchedEffect(Unit) { k.animateTo(1f, spec) }
    Box(modifier.fillMaxWidth().graphicsLayer {
        alpha = k.value.coerceIn(0f, 1f)
        if (!moves) return@graphicsLayer
        translationY = (1 - k.value) * 32.dp.toPx()
        scaleX = .92f + .08f * k.value; scaleY = scaleX
        transformOrigin = TransformOrigin(if (user) 1f else 0f, 1f)
    }) { content() }
}

/** Pastel container + legible icon tone of any accent, so fixed hues still read as M3 tonal pairs in light and dark. Orion ui/Common.kt tonal. */
@Composable
fun orionTonal(c: Color): Pair<Color, Color> {
    val hsl = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), it) }
    val light = MaterialTheme.colorScheme.surface.luminance() > .5f
    return Color.hsl(hsl[0], (hsl[1] * .7f).coerceAtMost(.75f), if (light) .88f else .26f) to Color.hsl(hsl[0], hsl[1].coerceAtMost(.8f), if (light) .3f else .82f)
}

/** Decorative MaterialShape that slowly turns; used behind hub tiles and page heroes. Orion ui/Settings.kt Spinner; turns at the full motion level only. */
@Composable
fun OrionSpinner(shape: RoundedPolygon, color: Color, size: Dp, modifier: Modifier = Modifier, periodMs: Int = 24_000) {
    val turn = if (IrisMotion.level.decorates) rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = "a")
        else remember { mutableFloatStateOf(0f) }
    // The outline is built once and the turn is applied in the draw phase only: ten of these turn on the hub at the same time.
    val outline = shape.toShape()
    Box(modifier.size(size).graphicsLayer { rotationZ = turn.value }.background(color, outline))
}

/**
 * Hub tile in the accent's tonal pair: shape-backed icon, a large turning shape in the corner, title and description at the
 * bottom. Orion ui/Settings.kt Bento; Iris passes texts and the click, and outlines the tile that is open in the two-pane layout.
 */
@Composable
fun OrionBento(title: String, desc: String, icon: ImageVector, accent: Color, shape: RoundedPolygon, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false, selected: Boolean = false, badge: String? = null, sharedKey: String? = null) {
    val (bg, fg) = orionTonal(accent)
    val outline = RoundedCornerShape(28.dp)
    Box(modifier.orionSharedBounds(sharedKey).orionSpringClick(outline, onClick = onClick).background(bg).then(if (selected) Modifier.border(2.dp, fg, outline) else Modifier)) {
        OrionSpinner(shape, fg.copy(.1f), if (compact) 120.dp else 168.dp, Modifier.align(Alignment.BottomEnd).offset(36.dp, 36.dp))
        CompositionLocalProvider(LocalContentColor provides fg) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).background(fg.copy(.14f), shape.toShape()), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp)) }
                    Spacer(Modifier.weight(1f))
                    badge?.let { Badge(containerColor = fg, contentColor = bg) { Text(it, Modifier.padding(horizontal = 4.dp)) } }
                }
                Spacer(Modifier.weight(1f))
                // Long words (German) shrink a little before they are cut.
                Text(title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.titleLargeEmphasized.fontSize))
                if (!compact) Text(desc, style = MaterialTheme.typography.bodySmall, color = fg.copy(.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Accent hues of the hub tiles. Orion ui/Settings.kt and ui/Xtra.kt. */
object OrionAccent {
    val Blue = Color(0xFF3B82F6); val Purple = Color(0xFFA855F7); val Sky = Color(0xFF38BDF8); val Orange = Color(0xFFF97316)
    val Green = Color(0xFF22C55E); val Pink = Color(0xFFEC4899); val Teal = Color(0xFF14B8A6); val Yellow = Color(0xFFEAB308)
    val Indigo = Color(0xFF6366F1); val Cyan = Color(0xFF06B6D4); val Fuchsia = Color(0xFFD946EF); val Red = Color(0xFFEF4444)
}

/** Hub section header with an optional trailing action. Orion ui/Settings.kt HubHeader. */
@Composable
fun OrionHubHeader(title: String, modifier: Modifier = Modifier, hint: String? = null, action: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(start = 8.dp, end = 0.dp, top = 16.dp, bottom = 2.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        action()
    }

/** Lets one item inside a column padded by [h] run to the screen edges. Orion ui/Common.kt bleed. */
fun Modifier.orionBleed(h: Dp) = layout { m, c ->
    val px = h.roundToPx()
    val wide = if (c.hasBoundedWidth) c.copy(minWidth = c.minWidth + 2 * px, maxWidth = c.maxWidth + 2 * px) else c
    val p = m.measure(wide)
    layout(if (c.hasBoundedWidth) p.width - 2 * px else p.width, p.height) { p.place(if (c.hasBoundedWidth) -px else 0, 0) }
}

/**
 * The tinted hero a page opens on: a large shape turning in the corner, the icon on a smaller one, the title in display type.
 * Orion ui/Settings.kt Page. It scrolls away with the page instead of staying pinned; [top] holds what sits above the icon
 * (Iris puts the back button there) and [topInset] keeps it clear of the status bar.
 */
@Composable
fun OrionPageHero(icon: ImageVector, title: String, desc: String, accent: Color, shape: RoundedPolygon, modifier: Modifier = Modifier, topInset: Dp = 0.dp, top: @Composable () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme; val (bg, fg) = orionTonal(accent)
    Box(modifier.fillMaxWidth().clipToBounds().background(Brush.verticalGradient(listOf(bg, cs.background)))) {
        OrionSpinner(shape, fg.copy(.08f), 260.dp, Modifier.align(Alignment.TopEnd).offset(70.dp, (-30).dp), periodMs = 40_000)
        // The status bar's height comes from the caller, measured outside any lazy list: read here, inside a list item, it was
        // lost when the item was composed anew and the back button slid up into the status bar.
        Column(Modifier.padding(top = topInset, bottom = 12.dp)) {
            top()
            Box(Modifier.padding(start = 24.dp, top = 8.dp).size(72.dp), contentAlignment = Alignment.Center) {
                OrionSpinner(shape, fg.copy(.16f), 72.dp, periodMs = 18_000)
                Icon(icon, null, Modifier.size(34.dp), tint = fg)
            }
            Text(title, Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp), style = MaterialTheme.typography.displaySmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (desc.isNotEmpty()) Text(desc, Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
        }
    }
}

// region tile-to-page transition (Orion ui/Settings.kt: the hub tile and its page share bounds)
val LocalOrionShared = staticCompositionLocalOf<androidx.compose.animation.SharedTransitionScope?> { null }
val LocalOrionVisibility = compositionLocalOf<androidx.compose.animation.AnimatedVisibilityScope?> { null }

/** Makes the shared-transition scopes of a navigation destination available to [orionSharedBounds] inside [content]. */
@Composable
fun OrionSharedScreen(shared: androidx.compose.animation.SharedTransitionScope, visibility: androidx.compose.animation.AnimatedVisibilityScope, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalOrionShared provides shared, LocalOrionVisibility provides visibility, content = content)

/** Pages are measured once and scaled through the container transform; remeasuring every frame was the jank. Orion PAGE_RESIZE. */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
private val PageResize = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds(androidx.compose.ui.layout.ContentScale.FillWidth, Alignment.TopCenter)

/** The tile with [key] and the page with the same key grow into each other. Outside a shared screen, or without movement, nothing happens. */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.orionSharedBounds(key: String?): Modifier {
    val shared = LocalOrionShared.current; val visibility = LocalOrionVisibility.current
    if (shared == null || visibility == null || key == null || !IrisMotion.level.moves) return this
    return with(shared) { this@orionSharedBounds.sharedBounds(rememberSharedContentState(key), visibility, resizeMode = PageResize) }
}
// endregion
