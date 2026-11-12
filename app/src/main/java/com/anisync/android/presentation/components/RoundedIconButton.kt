package com.anisync.android.presentation.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Reusable Material 3 Expressive icon button using library-provided shapes and sizes.
 * The optional highlight drives the native pressed interaction for drag-to-select controls.
 *
 * @param icon The icon to display inside the button
 * @param contentDescription Accessibility description for the icon
 * @param onClick Callback invoked when the button is clicked
 * @param modifier Modifier for the composable
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoundedIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    containerSize: DpSize = IconButtonDefaults.smallContainerSize(),
    shapes: IconButtonShapes = IconButtonDefaults.shapes()
) {
    val interaction = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    DisposableEffect(highlighted) {
        val press = PressInteraction.Press(with(density) { Offset(containerSize.width.toPx() / 2, containerSize.height.toPx() / 2) })
        if (highlighted) interaction.tryEmit(press)
        onDispose { if (highlighted) interaction.tryEmit(PressInteraction.Release(press)) }
    }
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.size(containerSize.width, containerSize.height),
        shapes = shapes,
        interactionSource = interaction,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * @deprecated Use [RoundedIconButton] instead. This alias is kept for backward compatibility.
 */
@Deprecated(
    message = "Use RoundedIconButton instead",
    replaceWith = ReplaceWith("RoundedIconButton(icon, contentDescription, onClick, modifier)")
)
@Composable
fun CircularIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) = RoundedIconButton(icon, contentDescription, onClick, modifier)

// --- PREVIEWS ---

@Preview(showBackground = true)
@Composable
private fun RoundedIconButtonSortPreview() {
    MaterialTheme {
        RoundedIconButton(
            icon = Icons.AutoMirrored.Filled.Sort,
            contentDescription = "Sort",
            onClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RoundedIconButtonGridPreview() {
    MaterialTheme {
        RoundedIconButton(
            icon = Icons.Default.GridView,
            contentDescription = "Toggle view",
            onClick = {}
        )
    }
}
