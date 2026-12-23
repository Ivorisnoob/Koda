package com.ivor.ivormusic.ui.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.announcements.MarkdownBlocks
import com.ivor.ivormusic.data.announcements.MarkdownBlocks.Block
import com.ivor.ivormusic.ui.settings.openExternal

/**
 * An announcement's Markdown body, drawn in the theme: headings in the type
 * scale, lists with their own markers, quotes on a tinted rail, and pictures
 * full width with rounded corners. Links open in the browser; only https ones
 * are links at all, so the file cannot hand the reader a `file:` or `intent:`.
 *
 * [resolveImage] turns a picture's written address (https, or a path in the
 * repository) into one Coil can load, or null to leave it out.
 */
@Composable
fun MarkdownContent(
    markdown: String,
    resolveImage: (String) -> String?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val blocks = remember(markdown) { MarkdownBlocks.parse(markdown) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        blocks.forEach { block -> MarkdownBlock(block, resolveImage, color) }
    }
}

@Composable
private fun MarkdownBlock(block: Block, resolveImage: (String) -> String?, color: Color) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    when (block) {
        is Block.Heading -> Text(
            text = annotated(block.text),
            style = when (block.level) {
                1 -> type.titleLarge
                2 -> type.titleMedium
                else -> type.titleSmall
            },
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier
                .padding(top = 4.dp)
                .semantics { heading() },
        )
        is Block.Paragraph -> Text(text = annotated(block.text), style = type.bodyLarge, color = color)
        is Block.Item -> Row(
            modifier = Modifier.padding(start = if (block.depth > 0) 20.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.widthIn(min = 18.dp), contentAlignment = Alignment.TopCenter) {
                if (block.marker != null) {
                    Text(
                        text = block.marker,
                        style = type.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                } else {
                    // A dot on the first line's centre, sized to the text.
                    Box(
                        modifier = Modifier
                            .padding(top = 9.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(scheme.primary)
                    )
                }
            }
            Text(text = annotated(block.text), style = type.bodyLarge, color = color, modifier = Modifier.weight(1f))
        }
        is Block.Quote -> Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.primary.copy(alpha = 0.5f))
            )
            Text(
                text = annotated(block.text),
                style = type.bodyLarge,
                fontStyle = FontStyle.Italic,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        is Block.Image -> {
            val url = resolveImage(block.url) ?: return
            AsyncImage(
                model = url,
                contentDescription = block.alt.ifBlank { null },
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.surfaceContainerHigh)
                    .heightIn(min = 48.dp)
                    .semantics { if (block.alt.isNotBlank()) contentDescription = block.alt },
            )
        }
        is Block.Code -> Surface(
            shape = RoundedCornerShape(16.dp),
            color = scheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = block.text,
                style = type.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = color,
                softWrap = false,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
        Block.Divider -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            color = scheme.outlineVariant,
        )
    }
}

@Composable
private fun annotated(spans: List<MarkdownBlocks.Span>): AnnotatedString {
    val scheme = MaterialTheme.colorScheme
    val linkStyle = TextLinkStyles(
        style = SpanStyle(color = scheme.primary, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
    )
    val codeStyle = SpanStyle(fontFamily = FontFamily.Monospace, background = scheme.surfaceContainerHighest)
    val context = LocalContext.current
    return remember(spans, scheme, context) {
        buildAnnotatedString {
            spans.forEach { span ->
                val style = SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = if (span.strike) TextDecoration.LineThrough else null,
                ).let { if (span.code) it.merge(codeStyle) else it }
                val link = span.link?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
                if (link != null) {
                    // Through openExternal, not the default handler, which
                    // throws when nothing on the phone can open the link.
                    withLink(LinkAnnotation.Url(link, linkStyle) { context.openExternal(link) }) {
                        withStyle(style) { append(span.text) }
                    }
                } else {
                    withStyle(style) { append(span.text) }
                }
            }
        }
    }
}
