package app.aura

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 声明式 UI 渲染器：插件不碰 Compose，返回 JSON 组件树，内核渲染为 MD3。
 * 受控组件集是安全边界的一部分——年龄确认、权限提示等关键元素不在其中。
 */
object DeclarativeRenderer {
    @Composable
    private fun ImageBlock(node: JsonObject) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val loader = remember(context) { auraImageLoader(context.applicationContext) }
        val url = node.str("url")
        if (url.isBlank()) return
        val width = node.num("width")
        val height = node.num("height")
        coil.compose.AsyncImage(
            model = coverImageRequest(url),
            imageLoader = loader,
            contentDescription = node.str("alt"),
            modifier = Modifier
                .then(if (width != null) Modifier.width(width.dp) else Modifier.fillMaxWidth())
                .then(if (height != null) Modifier.height(height.dp) else Modifier)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
    }



    @Composable
    fun Render(node: JsonObject, onEvent: (String, String?) -> Unit) {
        when (node.str("type")) {
            "column" -> ColumnBlock(node, onEvent)
            "row" -> RowBlock(node, onEvent)
            "text" -> TextBlock(node)
            "button" -> ButtonBlock(node, onEvent)
            "textButton" -> TextButtonBlock(node, onEvent)
            "input" -> InputBlock(node, onEvent)
            "switch" -> SwitchBlock(node, onEvent)
            "divider" -> HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            "spacer" -> Spacer(modifier = Modifier.height((node.num("height") ?: 12).dp))
            "progress" -> CircularProgressIndicator(modifier = Modifier.padding(8.dp))
            "card" -> CardBlock(node, onEvent)
            "image" -> ImageBlock(node)
            else -> Text(
                text = "未知组件：${node.str("type")}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    @Composable
    private fun Children(node: JsonObject, onEvent: (String, String?) -> Unit) {
        (node["children"] as? JsonArray)?.forEach { child ->
            (child as? JsonObject)?.let { Render(it, onEvent) }
        }
    }

    @Composable
    private fun ColumnBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        Column(
            modifier = Modifier.padding((node.num("padding") ?: 0).dp),
            verticalArrangement = Arrangement.spacedBy((node.num("spacing") ?: 8).dp),
        ) {
            Children(node, onEvent)
        }
    }

    @Composable
    private fun RowBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        Row(
            horizontalArrangement = Arrangement.spacedBy((node.num("spacing") ?: 8).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Children(node, onEvent)
        }
    }

    @Composable
    private fun TextBlock(node: JsonObject) {
        val style = when (node.str("style")) {
            "titleLarge" -> MaterialTheme.typography.titleLarge
            "titleMedium" -> MaterialTheme.typography.titleMedium
            "bodySmall" -> MaterialTheme.typography.bodySmall
            "labelLarge" -> MaterialTheme.typography.labelLarge
            else -> MaterialTheme.typography.bodyMedium
        }
        val color = when (node.str("color")) {
            "primary" -> MaterialTheme.colorScheme.primary
            "variant" -> MaterialTheme.colorScheme.onSurfaceVariant
            "error" -> MaterialTheme.colorScheme.error
            else -> androidx.compose.ui.graphics.Color.Unspecified
        }
        Text(
            text = node.str("text"),
            style = style,
            color = color,
            fontWeight = if (node.str("weight") == "bold") FontWeight.Bold else null,
        )
    }

    @Composable
    private fun ButtonBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        Button(
            onClick = { onEvent(node.str("action"), null) },
            modifier = if (node.bool("fill")) Modifier.fillMaxWidth() else Modifier,
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(node.str("title"))
        }
    }

    @Composable
    private fun TextButtonBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        TextButton(onClick = { onEvent(node.str("action"), null) }) {
            Text(node.str("title"))
        }
    }

    @Composable
    private fun InputBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        var value by remember(node.str("key")) { mutableStateOf(node.str("value")) }
        OutlinedTextField(
            value = value,
            onValueChange = {
                value = it
                onEvent("input:${node.str("key")}", it)
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(node.str("hint")) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
        )
    }

    @Composable
    private fun SwitchBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        var checked by remember(node.str("key")) { mutableStateOf(node.bool("value")) }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = node.str("title"),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(
                checked = checked,
                onCheckedChange = {
                    checked = it
                    onEvent("switch:${node.str("key")}", it.toString())
                },
            )
        }
    }

    @Composable
    private fun CardBlock(node: JsonObject, onEvent: (String, String?) -> Unit) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Children(node, onEvent)
            }
        }
    }

    private fun JsonObject.str(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.num(key: String): Int? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false
}
