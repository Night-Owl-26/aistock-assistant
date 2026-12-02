package com.aistock.assistant.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistock.assistant.R
import com.aistock.assistant.sync.SyncIssue
import com.aistock.assistant.ui.AppNav
import com.aistock.assistant.ui.components.AppCard
import com.aistock.assistant.ui.components.FormPage
import com.aistock.assistant.ui.components.LabelValue
import com.aistock.assistant.ui.components.LocalToast
import com.aistock.assistant.ui.components.SectionTitle
import kotlinx.coroutines.launch

/**
 * Staff sync in detail: when this phone last synced, what is still waiting, records from other phones that could not
 * be written here yet, and this phone's changes the server refused (which can be sent again once allowed).
 */
@Composable
fun SyncScreen(nav: AppNav, vm: MainViewModel) {
    val sync = vm.sync
    val status by sync.status.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var stuck by remember { mutableStateOf<List<SyncIssue>>(emptyList()) }
    var refused by remember { mutableStateOf<List<SyncIssue>>(emptyList()) }
    // Reload the lists whenever a round finishes or the counts change.
    LaunchedEffect(status.lastOk, status.stuck, status.refused, status.running) {
        stuck = try { sync.stuck() } catch (e: Exception) { emptyList() }
        refused = try { sync.refused() } catch (e: Exception) { emptyList() }
    }

    FormPage(title = stringResource(R.string.sync_title), onBack = nav.back) {
        AppCard(Modifier.fillMaxWidth()) {
            LabelValue(stringResource(R.string.sync_last),
                if (status.lastOk > 0) android.text.format.DateUtils.getRelativeTimeSpanString(status.lastOk).toString() else stringResource(R.string.sync_not_yet))
            LabelValue(stringResource(R.string.sync_waiting_label), status.waiting.toString())
            status.problem?.let {
                LabelValue(stringResource(R.string.sync_last_problem), "")
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (status.problem == null && status.waiting == 0 && status.stuck == 0 && status.refused == 0 && status.lastOk > 0) {
                Text(stringResource(R.string.sync_all_good), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = { scope.launch { sync.syncNow() } }, enabled = !status.running, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (status.running) R.string.sync_starting else R.string.sync_now))
            }
        }

        if (stuck.isNotEmpty()) {
            SectionTitle(stringResource(R.string.sync_stuck_title, status.stuck))
            Text(stringResource(R.string.sync_stuck_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (i in stuck) IssueCard(i, i.reason)
        }

        if (refused.isNotEmpty()) {
            SectionTitle(stringResource(R.string.sync_refused_title, status.refused))
            for (i in refused) {
                IssueCard(i, reasonText(i.reason) + " · " + stringResource(if (i.undone) R.string.sync_refused_undone else R.string.sync_refused_kept))
            }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (refused.any { !it.undone }) Button(onClick = {
                    scope.launch {
                        val n = sync.retryRefused()
                        toast(ctx.getString(R.string.sync_sent_again, n))
                    }
                }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.sync_send_again)) }
                OutlinedButton(onClick = { scope.launch { sync.clearRefused(); refused = emptyList() } }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.sync_clear_list))
                }
            }
        }
    }
}

@Composable
private fun IssueCard(i: SyncIssue, detail: String) {
    AppCard(Modifier.fillMaxWidth()) {
        Text(i.table.replace('_', ' ') + " · " + i.id.takeLast(8), style = MaterialTheme.typography.titleSmall)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(android.text.format.DateUtils.getRelativeTimeSpanString(i.at).toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

/** The server's refusal codes (server/src/sync.js) in the person's words. */
@Composable
private fun reasonText(code: String): String = when (code) {
    "staff_cannot_change" -> stringResource(R.string.sync_why_staff_cannot_change)
    "staff_cannot_delete" -> stringResource(R.string.sync_why_staff_cannot_delete)
    "staff_money_off" -> stringResource(R.string.sync_why_staff_money_off)
    "not_allowed", "unknown_table" -> stringResource(R.string.sync_why_not_allowed)
    "bad_change" -> stringResource(R.string.sync_why_bad_change)
    else -> code
}
