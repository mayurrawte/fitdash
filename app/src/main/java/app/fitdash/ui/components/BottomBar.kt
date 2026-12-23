package app.fitdash.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Type

data class NavItem(val label: String, val icon: ImageVector)

private val BarShape = RoundedCornerShape(24.dp)
private val ItemShape = RoundedCornerShape(18.dp)

@Composable
fun BottomBar(items: List<NavItem>, pager: PagerState, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(12.dp, BarShape, ambientColor = Palette.Accent.copy(alpha = 0.13f), spotColor = Palette.Accent.copy(alpha = 0.13f))
            .clip(BarShape)
            .background(Palette.Glass)
            .border(1.dp, Palette.Divider, BarShape)
            .padding(6.dp),
    ) {
        items.forEachIndexed { i, item ->
            val selected = pager.currentPage == i
            val colour = if (selected) Palette.OnAccent else Palette.Muted
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(ItemShape)
                    .background(if (selected) Palette.Accent else Color.Transparent)
                    .selectable(selected, role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, null, Modifier.size(22.dp), tint = colour)
                // In dp: the bar has a fixed height, so its labels do not grow with the font size.
                Text(item.label, style = Type.label.copy(fontSize = with(LocalDensity.current) { 11.dp.toSp() }), color = colour, maxLines = 1)
            }
        }
    }
}
