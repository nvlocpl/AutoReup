package com.locstudio.autoreup.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Core Neo-Brutalism block card with thick dark border and zero-blur hard offset shadow.
 * Pressing the card depresses the foreground surface into the shadow for a tactile key feel.
 */
@Composable
fun NeoBrutalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = NeoPalette.White,
    borderColor: Color = NeoPalette.Ink,
    borderWidth: Dp = 2.5.dp,
    shadowOffset: Dp = 4.dp,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    fillHeight: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressShift by animateDpAsState(
        targetValue = if (onClick != null && isPressed) (shadowOffset - 1.dp) else 0.dp,
        animationSpec = spring(stiffness = 900f),
        label = "neoPressShift"
    )

    Box(
        modifier = modifier.padding(end = shadowOffset, bottom = shadowOffset)
    ) {
        // Hard solid offset shadow
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffset, y = shadowOffset)
                .background(color = borderColor, shape = shape)
        )

        val clickableModifier = if (onClick != null) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .offset(x = pressShift, y = pressShift)
                .clip(shape)
                .background(containerColor, shape)
                .border(borderWidth, borderColor, shape)
                .then(clickableModifier)
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Tactile Neo-Brutalism action button with icon + bold label.
 */
@Composable
fun NeoBrutalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = NeoPalette.YellowBg,
    contentColor: Color = NeoPalette.Ink,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    shadowOffset: Dp = 4.dp,
    cornerRadius: Dp = 14.dp,
    fillHeight: Boolean = false
) {
    val effectiveBg = if (enabled) containerColor else NeoPalette.SoftGray
    val effectiveContent = if (enabled) contentColor else Color(0xFF9CA3AF)

    NeoBrutalCard(
        modifier = modifier,
        containerColor = effectiveBg,
        shadowOffset = if (enabled) shadowOffset else 2.dp,
        cornerRadius = cornerRadius,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
        fillHeight = fillHeight,
        onClick = if (enabled) onClick else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = effectiveContent,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = effectiveContent,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Nested square icon badge matching the reference screenshot's saturated icon tiles.
 */
@Composable
fun NeoIconBadge(
    icon: ImageVector,
    badgeColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconTint: Color = Color.White
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier.padding(end = 2.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .offset(x = 2.dp, y = 2.dp)
                .background(NeoPalette.Ink, shape)
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(badgeColor, shape)
                .border(2.dp, NeoPalette.Ink, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}

/**
 * Small circular top-right status checkmark matching the screenshot's corner badge.
 */
@Composable
fun NeoStatusCheckBadge(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (active) NeoPalette.SuccessGreen else NeoPalette.White)
            .border(2.dp, NeoPalette.Ink, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (active) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = NeoPalette.Ink,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * Feature tile card modeled directly after the 2-column grid cards in the reference image.
 */
@Composable
fun NeoFeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    cardColor: Color,
    badgeColor: Color,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NeoBrutalCard(
        modifier = modifier,
        containerColor = cardColor,
        cornerRadius = 16.dp,
        shadowOffset = 4.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        fillHeight = true,
        onClick = onClick
    ) {
        NeoStatusCheckBadge(
            active = active,
            modifier = Modifier.align(Alignment.TopEnd)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 2.dp, end = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NeoIconBadge(
                icon = icon,
                badgeColor = badgeColor,
                size = 42.dp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                ),
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Section header with triangular accent indicator like the reference screenshot.
 */
@Composable
fun NeoSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    accentColor: Color = NeoPalette.MintAccent,
    trailing: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            NeoTagChip(text = trailing, backgroundColor = NeoPalette.White)
        }
    }
}

@Composable
fun NeoTagChip(
    text: String,
    backgroundColor: Color = NeoPalette.White,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor, shape)
            .border(1.8.dp, NeoPalette.Ink, shape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
