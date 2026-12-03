package com.homa.sms.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.homa.sms.R
import com.homa.sms.data.MessageEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    message: MessageEntity,
    onDismiss: () -> Unit,
    /** Detected one-time code in [message], shown as a dedicated copy action. */
    otpCode: String?,
    onCopyCode: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onShare: () -> Unit,
    onToggleStar: () -> Unit,
    onDelete: () -> Unit,
    onDetails: () -> Unit,
    onSelect: () -> Unit,
    onBlock: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        if (otpCode != null) {
            SheetAction(
                icon = Icons.Default.Password,
                label = stringResource(R.string.copy_code),
                onClick = onCopyCode,
            )
        }
        SheetAction(
            icon = Icons.Default.ContentCopy,
            label = stringResource(R.string.copy),
            onClick = onCopy,
        )
        SheetAction(
            icon = Icons.AutoMirrored.Filled.Forward,
            label = stringResource(R.string.forward),
            onClick = onForward,
        )
        SheetAction(
            icon = Icons.Default.Share,
            label = stringResource(R.string.share),
            onClick = onShare,
        )
        SheetAction(
            icon = if (message.starred) Icons.Default.Star else Icons.Default.StarBorder,
            label = stringResource(if (message.starred) R.string.unstar else R.string.star),
            onClick = onToggleStar,
        )
        SheetAction(
            icon = Icons.Default.Checklist,
            label = stringResource(R.string.select),
            onClick = onSelect,
        )
        SheetAction(
            icon = Icons.Default.Block,
            label = stringResource(R.string.block_sender),
            onClick = onBlock,
        )
        SheetAction(
            icon = Icons.Default.Info,
            label = stringResource(R.string.details),
            onClick = onDetails,
        )
        SheetAction(
            icon = Icons.Default.Delete,
            label = stringResource(R.string.delete),
            onClick = onDelete,
        )
    }
}

@Composable
fun SheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(label)
    }
}
