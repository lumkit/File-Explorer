package io.github.lumkit.explorer.common.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import fileexplorer.composeapp.generated.resources.Res
import fileexplorer.composeapp.generated.resources.ic_search
import fileexplorer.composeapp.generated.resources.text_search
import io.github.lumkit.explorer.ui.theme.ExplorerTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun SearchRow(
    modifier: Modifier = Modifier,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
) {
    Row(
        modifier = modifier.clip(CircleShape)
            .border(1.dp, shape = CircleShape, color = ExplorerTheme.colorScheme.outline)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Icon(
            painter = painterResource(Res.drawable.ic_search),
            contentDescription = null,
            tint = ExplorerTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp)
        )

        ExplorerTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(stringResource(Res.string.text_search))
            },
            modifier = Modifier.weight(1f),
            singleLine = singleLine,
        )
    }
}