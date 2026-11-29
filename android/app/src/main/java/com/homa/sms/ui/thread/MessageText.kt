package com.homa.sms.ui.thread

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.homa.sms.ui.common.LinkKind
import com.homa.sms.ui.common.MessageLink
import com.homa.sms.ui.common.MessageLinks

/**
 * Builds the bubble text with highlighted search matches and tappable links.
 *
 * [textColor] is the bubble's own body colour, so links stay visible on both
 * bubble sides instead of blending into the sent-bubble background.
 */
@Composable
fun messageText(
    body: String,
    highlight: String,
    textColor: Color,
    incoming: Boolean,
): AnnotatedString {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    // On a sent (primary) bubble the primary link colour would disappear into
    // the background, so links borrow the bubble's own text colour and rely on
    // the underline for affordance.
    val linkColor = if (incoming) colors.primary else textColor
    // Highlighted text uses the paired container/on-container roles: a lighter
    // band with dark text in light mode and the reverse in dark mode. Merely
    // tinting the background left white sent-bubble text unreadable on it.
    val highlightColor = colors.tertiaryContainer
    val highlightTextColor = colors.onTertiaryContainer

    return remember(
        body,
        highlight,
        linkColor,
        highlightColor,
        highlightTextColor,
        context,
    ) {
        buildAnnotatedString {
            append(body)

            if (highlight.isNotBlank()) {
                var index = body.indexOf(highlight, ignoreCase = true)
                while (index >= 0) {
                    addStyle(
                        SpanStyle(background = highlightColor, color = highlightTextColor),
                        index,
                        index + highlight.length,
                    )
                    index = body.indexOf(highlight, index + highlight.length, ignoreCase = true)
                }
            }

            MessageLinks.find(body).forEach { link ->
                addLink(
                    LinkAnnotation.Clickable(
                        tag = "message-link-${link.start}",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                        linkInteractionListener = {
                            openLink(context, link)
                        },
                    ),
                    start = link.start,
                    end = link.end,
                )
            }
        }
    }
}

private fun openLink(context: Context, link: MessageLink) {
    val uri = when (link.kind) {
        LinkKind.URL -> Uri.parse(
            if (link.text.startsWith("www.", ignoreCase = true)) "https://${link.text}"
            else link.text
        )
        LinkKind.EMAIL -> Uri.parse("mailto:${link.text}")
        LinkKind.PHONE -> Uri.parse(
            "tel:" + link.text.filter { it.isDigit() || it == '+' }
        )
    }
    val intent = when (link.kind) {
        LinkKind.URL -> Intent(Intent.ACTION_VIEW, uri)
        LinkKind.EMAIL -> Intent(Intent.ACTION_SENDTO, uri)
        LinkKind.PHONE -> Intent(Intent.ACTION_DIAL, uri)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No dialer/browser/mail app installed.
    }
}
