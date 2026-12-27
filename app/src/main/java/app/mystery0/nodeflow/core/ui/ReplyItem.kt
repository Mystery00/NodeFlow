package app.mystery0.nodeflow.core.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.core.designsystem.component.HtmlText
import app.mystery0.nodeflow.core.designsystem.component.LocalMemberTags
import app.mystery0.nodeflow.core.designsystem.component.UserAvatar
import app.mystery0.nodeflow.core.designsystem.component.memberTagsFor
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowMotion
import app.mystery0.nodeflow.core.model.Reply
import app.mystery0.nodeflow.core.model.ReplyReference

internal val Reply.htmlContentKey: String get() = "reply:$topicId:$id"

@Composable
fun ReplyItem(
    reply: Reply,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    isTopicAuthor: Boolean = false,
    showDirectReplyAction: Boolean = false,
    onMoreClick: () -> Unit = {},
    onReplyClick: () -> Unit = {},
    onReferenceClick: (ReplyReference) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onImageClick: (String) -> Unit = {},
    onUrlClick: (String) -> Boolean = { false },
) {
    val authorNavigationTarget = replyAuthorNavigationTarget(reply)
    val containerColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        label = "reply-highlight-color",
    )
    Column(modifier = modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(enabled = authorNavigationTarget != null) {
                            authorNavigationTarget?.let(onUserClick)
                        }
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(
                        avatarUrl = reply.author.avatarUrl,
                        username = reply.author.username,
                        size = 32.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val memberTags = memberTagsFor(LocalMemberTags.current, reply.author.username)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = reply.author.username,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isTopicAuthor) {
                                TopicAuthorBadge()
                            }
                            memberTags.forEach { tag ->
                                MemberTagChip(tag)
                            }
                        }
                        val time = formatEpochSeconds(reply.createdAtEpochSeconds)
                        Text(
                            text = replyMetadataText(reply.floor, time, reply.thanks),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = if (showDirectReplyAction) onReplyClick else onMoreClick,
                    modifier = Modifier.semantics {
                        contentDescription = if (showDirectReplyAction) {
                            "回复 @${reply.author.username} #${reply.floor}"
                        } else {
                            "更多操作"
                        }
                    },
                ) {
                    Crossfade(
                        targetState = showDirectReplyAction,
                        animationSpec = tween(NodeFlowMotion.MICRO_DURATION_MS),
                        label = "replyAction",
                    ) { direct ->
                        Icon(
                            if (direct) Icons.AutoMirrored.Outlined.Reply else Icons.Outlined.MoreVert,
                            contentDescription = null,
                        )
                    }
                }
            }
            reply.reference?.let { reference ->
                ReplyReferencePreview(
                    reference = reference,
                    onClick = onReferenceClick,
                )
            }
            HtmlText(
                html = reply.contentRendered,
                contentKey = reply.htmlContentKey,
                onImageClick = onImageClick,
                onUrlClick = { url ->
                    val reference = reply.reference
                    val username = memberUsernameFromUrl(url)
                    if (reference != null && username != null &&
                        reference.author.username.equals(username, ignoreCase = true)
                    ) {
                        onReferenceClick(reference)
                        true
                    } else {
                        onUrlClick(url)
                    }
                },
            )
        }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )
    }
}

/** 楼主标识：与用户名并排的小徽标。 */
@Composable
private fun TopicAuthorBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            text = "楼主",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

/**
 * 回复是否来自楼主。V2EX 用户名不区分大小写；
 * 作者名解析失败为空时不能与空用户名误判为同一人。
 */
fun isReplyFromTopicAuthor(replyUsername: String, topicAuthorUsername: String): Boolean =
    replyUsername.isNotBlank() &&
            topicAuthorUsername.isNotBlank() &&
            replyUsername.trim().equals(topicAuthorUsername.trim(), ignoreCase = true)

internal fun replyMetadataText(floor: Int, time: String, thanks: Int): String = buildString {
    append("#")
    append(floor)
    if (time.isNotBlank()) {
        append(" · ")
        append(time)
    }
    if (thanks > 0) {
        append(" · ❤️ ")
        append(thanks)
    }
}

internal fun replyAuthorNavigationTarget(reply: Reply): String? =
    reply.author.username.trim().takeIf { it.isNotBlank() }

internal fun memberUsernameFromUrl(url: String): String? {
    val cleanUrl = url
        .substringBefore('?')
        .substringBefore('#')
        .trimEnd('/')
    val prefix = V2EX_MEMBER_URL_PREFIXES.firstOrNull { cleanUrl.startsWith(it) } ?: return null
    return cleanUrl.removePrefix(prefix)
        .takeIf { it.isNotBlank() && '/' !in it }
}

private val V2EX_MEMBER_URL_PREFIXES = listOf(
    "/member/",
    "https://www.v2ex.com/member/",
    "http://www.v2ex.com/member/",
)

@Composable
private fun ReplyReferencePreview(
    reference: ReplyReference,
    onClick: (ReplyReference) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick(reference) },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "#${reference.floor} · ${reference.author.username}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = reference.excerpt,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
