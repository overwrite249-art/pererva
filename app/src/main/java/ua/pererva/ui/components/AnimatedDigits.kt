package ua.pererva.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle

/** Odometer-style text: every changed character rolls in from above. */
@Composable
fun AnimatedDigits(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, ch ->
            // Key by position from the right so "10:00" → "9:59" rolls the right digits.
            val slot = text.length - index
            key(slot) {
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically(spring(dampingRatio = 0.62f, stiffness = 420f)) { -it } + fadeIn()) togetherWith
                        (slideOutVertically(spring(stiffness = 420f)) { it / 2 } + fadeOut())
                },
                label = "digit",
            ) { c -> Text(c.toString(), style = style) }
            }
        }
    }
}
