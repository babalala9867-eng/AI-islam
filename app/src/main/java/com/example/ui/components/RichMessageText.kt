package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmiriFamily
import com.example.ui.theme.InterFamily

private val ARABIC_REGEX = Regex("[\\u0600-\\u06FF]")

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Bullet(val marker: String, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

@Composable
fun RichMessageText(
    markdown: String,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val quoteBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    val quoteBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val baseSize = when (block.level) {
                        1 -> 19f
                        2 -> 17f
                        else -> 15.5f
                    }
                    Text(
                        text = buildInlineStyled(block.text),
                        style = TextStyle(
                            fontFamily = if (containsArabic(block.text)) AmiriFamily else InterFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (baseSize * fontScale).sp,
                            lineHeight = ((baseSize + 7f) * fontScale).sp,
                            color = primaryColor,
                            textDirection = TextDirection.Content
                        ),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                is MdBlock.Quote -> {
                    val isArabic = containsArabic(block.text)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(quoteBg)
                            .border(1.dp, quoteBorder, RoundedCornerShape(12.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .background(primaryColor)
                        )
                        Text(
                            text = buildInlineStyled(block.text),
                            style = TextStyle(
                                fontFamily = if (isArabic) AmiriFamily else InterFamily,
                                fontSize = ((if (isArabic) 19f else 14.5f) * fontScale).sp,
                                lineHeight = ((if (isArabic) 31f else 22f) * fontScale).sp,
                                fontWeight = if (isArabic) FontWeight.Normal else FontWeight.Normal,
                                fontStyle = if (isArabic) FontStyle.Normal else FontStyle.Italic,
                                color = onSurface,
                                textDirection = TextDirection.Content
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                is MdBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = block.marker,
                            style = TextStyle(
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = (15f * fontScale).sp,
                                lineHeight = (23f * fontScale).sp,
                                color = primaryColor
                            )
                        )
                        Text(
                            text = buildInlineStyled(block.text),
                            style = TextStyle(
                                fontFamily = if (containsArabicOnlyHeavy(block.text)) AmiriFamily else InterFamily,
                                fontSize = (15f * fontScale).sp,
                                lineHeight = (23.5f * fontScale).sp,
                                color = onSurface,
                                textDirection = TextDirection.Content
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Paragraph -> {
                    val isHeavyArabic = containsArabicOnlyHeavy(block.text)
                    Text(
                        text = buildInlineStyled(block.text),
                        style = TextStyle(
                            fontFamily = if (isHeavyArabic) AmiriFamily else InterFamily,
                            fontSize = ((if (isHeavyArabic) 17.5f else 15.2f) * fontScale).sp,
                            lineHeight = ((if (isHeavyArabic) 28f else 24f) * fontScale).sp,
                            color = onSurface,
                            textDirection = TextDirection.Content
                        )
                    )
                }
            }
        }
    }
}

private fun containsArabic(text: String): Boolean = ARABIC_REGEX.containsMatchIn(text)

private fun containsArabicOnlyHeavy(text: String): Boolean {
    if (text.isEmpty()) return false
    val arabicCount = ARABIC_REGEX.findAll(text).count()
    return arabicCount > text.length / 3
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val result = mutableListOf<MdBlock>()
    val paragraphBuffer = mutableListOf<String>()
    val quoteBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            result.add(MdBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    fun flushQuote() {
        if (quoteBuffer.isNotEmpty()) {
            result.add(MdBlock.Quote(quoteBuffer.joinToString("\n")))
            quoteBuffer.clear()
        }
    }

    val numberedRegex = Regex("^(\\d+\\.)\\s+(.*)$")

    for (rawLine in lines) {
        val line = rawLine.trimEnd()
        val trimmed = line.trim()

        when {
            trimmed.isEmpty() -> {
                flushParagraph()
                flushQuote()
            }
            trimmed.startsWith("### ") -> {
                flushParagraph(); flushQuote()
                result.add(MdBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            }
            trimmed.startsWith("## ") -> {
                flushParagraph(); flushQuote()
                result.add(MdBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            }
            trimmed.startsWith("# ") -> {
                flushParagraph(); flushQuote()
                result.add(MdBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            }
            trimmed.startsWith(">") -> {
                flushParagraph()
                quoteBuffer.add(trimmed.removePrefix(">").trimStart())
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                flushParagraph(); flushQuote()
                result.add(MdBlock.Bullet("•", trimmed.drop(2).trim()))
            }
            numberedRegex.matches(trimmed) -> {
                flushParagraph(); flushQuote()
                val match = numberedRegex.find(trimmed)!!
                result.add(MdBlock.Bullet(match.groupValues[1], match.groupValues[2]))
            }
            else -> {
                flushQuote()
                paragraphBuffer.add(trimmed)
            }
        }
    }
    flushParagraph()
    flushQuote()
    return result
}

private fun buildInlineStyled(text: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            if (text.startsWith("**", i)) {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                    continue
                }
            }
            if (text[i] == '*' && (i + 1 < text.length && text[i + 1] != ' ')) {
                val end = text.indexOf('*', i + 1)
                if (end != -1) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Medium))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                    continue
                }
            }
            append(text[i])
            i++
        }
    }
}
