package com.gitstore.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private sealed interface NoteBlock {
    data class Heading(val level: Int, val text: String) : NoteBlock
    data class Bullet(val text: String) : NoteBlock
    data class CodeBlock(val code: String) : NoteBlock
    data class Paragraph(val text: String) : NoteBlock
}

private fun parseSimpleMarkdown(raw: String): List<NoteBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<NoteBlock>()
    val codeBuffer = StringBuilder()
    var inCode = false

    for (rawLine in lines) {
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks.add(NoteBlock.CodeBlock(codeBuffer.toString().trimEnd()))
                codeBuffer.clear()
                inCode = false
            } else {
                inCode = true
            }
            continue
        }
        if (inCode) {
            codeBuffer.appendLine(rawLine)
            continue
        }
        if (trimmed.isEmpty()) continue
        when {
            trimmed.startsWith("### ") -> blocks.add(NoteBlock.Heading(3, cleanInline(trimmed.removePrefix("### "))))
            trimmed.startsWith("## ") -> blocks.add(NoteBlock.Heading(2, cleanInline(trimmed.removePrefix("## "))))
            trimmed.startsWith("# ") -> blocks.add(NoteBlock.Heading(1, cleanInline(trimmed.removePrefix("# "))))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                blocks.add(NoteBlock.Bullet(cleanInline(trimmed.drop(2))))
            }
            else -> blocks.add(NoteBlock.Paragraph(cleanInline(trimmed)))
        }
    }
    if (inCode && codeBuffer.isNotEmpty()) {
        blocks.add(NoteBlock.CodeBlock(codeBuffer.toString().trimEnd()))
    }
    return blocks
}

private fun cleanInline(text: String): String =
    text
        .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")

@Composable
fun ReleaseNotesView(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { parseSimpleMarkdown(markdown) }
    if (blocks.isEmpty()) {
        Text(
            text = "该版本暂未提供更新日志。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is NoteBlock.Heading -> Text(
                    text = block.text,
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp),
                )
                is NoteBlock.Bullet -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        modifier = Modifier.weight(1f),
                    )
                }
                is NoteBlock.CodeBlock -> Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = block.code,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                is NoteBlock.Paragraph -> Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                )
            }
        }
    }
}
