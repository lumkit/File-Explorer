package io.github.lumkit.explorer.common.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import io.github.lumkit.explorer.ui.theme.ExplorerTheme

@Composable
fun ExplorerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = ExplorerTheme.typography.bodyMedium,
    placeholder: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    BasicTextField(
        value,
        onValueChange,
        modifier,
        enabled,
        readOnly,
        textStyle,
        keyboardOptions,
        keyboardActions,
        singleLine,
        maxLines,
        minLines,
        visualTransformation,
        cursorBrush = SolidColor(cursorColor(isError)),
        decorationBox = { innerTextField ->
            Box(
                contentAlignment = Alignment.CenterStart,
            ) {
                placeholder?.also {
                    if (value.isEmpty()) {
                        ProvideTextStyle(textStyle.copy(color = ExplorerTheme.colorScheme.secondary)) {
                            it()
                        }
                    }
                }
                innerTextField()
            }
        }
    )
}

@Composable
fun cursorColor(isError: Boolean): Color = if (isError) ExplorerTheme.colorScheme.error else ExplorerTheme.colorScheme.onSurface

@Preview
@Composable
private fun ExplorerTextFieldPreview() {
    ExplorerTheme {
        ExplorerTextField(
            "",
            {},
            placeholder = {
                Text("请输入内容")
            }
        )
    }
}