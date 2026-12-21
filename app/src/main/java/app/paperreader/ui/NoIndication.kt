package app.paperreader.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode

/**
 * No ripple anywhere, on any screen: the plan's global constraint is "No accent colour, no
 * ripples, no elevation." Every screen provides this via
 * `CompositionLocalProvider(LocalIndication provides NoIndication)` around its whole body, so
 * every `clickable`/`combinedClickable` in scope -- including any nested in a `DropdownMenu` or
 * `AlertDialog`, which are composed as siblings rather than descendants -- picks up no Material
 * ripple instead of falling back to whatever `LocalIndication.current` the surrounding
 * `MaterialTheme` would otherwise supply.
 */
object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = System.identityHashCode(this)
}
