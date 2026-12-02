package my.hana.meena.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CollapsibleWidget(
    title: String,
    modifier: Modifier = Modifier,
    collapsedSummary: (@Composable () -> Unit)? = null,
    isCollapsed: Boolean = false,
    initiallyExpanded: Boolean = !isCollapsed,
    onToggleCollapse: ((Boolean) -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var localCollapsed by remember(isCollapsed, initiallyExpanded) {
        mutableStateOf(if (onToggleCollapse != null) isCollapsed else !initiallyExpanded)
    }
    var showMoveButtons by remember { mutableStateOf(false) }
    val effectiveCollapsed = if (onToggleCollapse != null) isCollapsed else localCollapsed
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = my.hana.meena.theme.MeenaSpacing.m)
    ) {
        // Widget Header: tap to collapse, long-press to show move buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (showMoveButtons) {
                            showMoveButtons = false
                        } else {
                            val next = !effectiveCollapsed
                            localCollapsed = next
                            onToggleCollapse?.invoke(next)
                        }
                    },
                    onLongClick = {
                        if (onMoveUp != null || onMoveDown != null) {
                            showMoveButtons = !showMoveButtons
                        }
                    }
                )
                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.lowercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (showMoveButtons) {
                Row(horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                    if (onMoveUp != null) {
                        Text(
                            text = "up",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .metroClickable { onMoveUp(); showMoveButtons = false }
                                .padding(my.hana.meena.theme.MeenaSpacing.s)
                        )
                    }
                    if (onMoveDown != null) {
                        Text(
                            text = "down",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .metroClickable { onMoveDown(); showMoveButtons = false }
                                .padding(my.hana.meena.theme.MeenaSpacing.s)
                        )
                    }
                    Text(
                        text = "done",
                        style = MaterialTheme.typography.labelSmall,
                        color = my.hana.meena.theme.MeenaTextMuted,
                        modifier = Modifier
                            .metroClickable { showMoveButtons = false }
                            .padding(my.hana.meena.theme.MeenaSpacing.s)
                    )
                }
            } else if (effectiveCollapsed && collapsedSummary != null) {
                collapsedSummary()
            }
        }

        // Expandable / Collapsible Body with Smooth Animation
        AnimatedVisibility(
            visible = !effectiveCollapsed,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.s)) {
                content()
            }
        }
    }
}

