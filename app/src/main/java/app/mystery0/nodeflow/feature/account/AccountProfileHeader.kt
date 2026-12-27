package app.mystery0.nodeflow.feature.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.model.User
import app.mystery0.nodeflow.core.ui.ProfileIdentityRow
import app.mystery0.nodeflow.core.ui.formatAccountJoinDate

@Composable
internal fun AccountProfileHeader(user: User) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ProfileIdentityRow(user)
        val metadata = listOfNotNull(
            user.memberNumber?.let { stringResource(R.string.account_member_number, "%,d".format(it)) },
            formatAccountJoinDate(user.createdAtEpochSeconds)?.let { stringResource(R.string.account_joined_date, it) },
            user.dailyActivityRank?.let { stringResource(R.string.account_activity_rank, "%,d".format(it)) },
        )
        if (metadata.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                metadata.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        user.bio?.takeIf(String::isNotBlank)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
