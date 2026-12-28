package com.example.admin

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.UpdateManager
import com.example.ui.theme.MorganTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun DownloadButton(label: String, url: String) {
    val context = LocalContext.current
    Button(onClick = {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, "Install a web browser to download Morgan.", Toast.LENGTH_LONG).show() }
    }) { Text(label) }
}

@Composable
fun AdminUpdateApprovalCard(manager: UpdateManager) {
    val build = manager.pending
    val scope = rememberCoroutineScope()
    var expanded by remember(build?.code) { mutableStateOf(false) }
    var notes by remember(build?.code) { mutableStateOf(build?.notes.orEmpty()) }
    var mandatory by remember(build?.code) { mutableStateOf(false) }
    val colors = MorganTheme.colors
    ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceElevated, contentColor = colors.textPrimary)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (build == null) "Morgan releases" else "Pending Update Ready for Approval · v${build.name}",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (build != null) TextButton(onClick = { expanded = true }) { Text("Review") }
                else TextButton(enabled = !manager.busy, onClick = { scope.launch { manager.refresh() } }) { Text("Refresh") }
            }
            if (manager.message.isNotEmpty()) Text(manager.message, style = MaterialTheme.typography.bodySmall)
            if (manager.retryCode > 0) TextButton(enabled = !manager.busy, onClick = manager::retry) {
                Text("Retry broadcast")
            }
        }
    }
    if (expanded && build != null) AlertDialog(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        onDismissRequest = { expanded = false },
        containerColor = colors.surfaceElevated,
        title = { Text("Morgan v${build.name} · ${build.code}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadButton("Test APK", build.apk)
                OutlinedTextField(value = notes, onValueChange = { notes = it.take(2000) },
                    label = { Text("Release notes") }, minLines = 2, maxLines = 6, enabled = !manager.busy)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Force / Mandatory Update", Modifier.weight(1f))
                    com.example.ui.components.NothingToggleSwitch(checked = mandatory, onCheckedChange = { mandatory = it }, enabled = !manager.busy)
                }
                if (manager.message.isNotBlank()) Text(manager.message)
                TextButton(onClick = { scope.launch { manager.refresh() } }) { Text("Refresh build") }
            }
        },
        confirmButton = {
            Button(enabled = !manager.busy, onClick = { manager.approve(build, notes, mandatory) }) {
                Text(if (manager.busy) "Approving…" else "Approve & Notify All Users")
            }
        },
        dismissButton = { TextButton(onClick = { expanded = false }) { Text("Close") } }
    )
}

@Composable
fun ReleaseNotices(manager: UpdateManager, admin: Boolean, consoleOpen: Boolean, openConsole: () -> Unit) {
    LaunchedEffect(manager) {
        withFrameNanos { }
        withFrameNanos { }
        manager.listen()
    }
    LaunchedEffect(manager, admin, consoleOpen) {
        if (admin) {
            withFrameNanos { }
            withFrameNanos { }
            manager.refresh()
        }
    }
    val pending = manager.pending
    var hidden by remember(pending?.code) { mutableStateOf(false) }
    if (admin && !consoleOpen && pending != null && !hidden) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Pending Update Ready for Approval · v${pending.name}", style = MaterialTheme.typography.titleSmall)
                    Text(pending.notes, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Row {
                        DownloadButton("Test APK", pending.apk)
                        TextButton(onClick = openConsole) { Text("Review") }
                        TextButton(onClick = { hidden = true }) { Text("Hide") }
                    }
                }
            }
        }
    }
    val release = manager.approved ?: return
    LaunchedEffect(release.code, UpdateManager.notificationRequested) {
        if (UpdateManager.notificationRequested) manager.clearSnooze(release.code)
    }
    val until = manager.until
    var show by remember(release, until) {
        mutableStateOf(release.needsPrompt(BuildConfig.VERSION_CODE, System.currentTimeMillis(), until))
    }
    LaunchedEffect(release, until) {
        if (!show && release.code > BuildConfig.VERSION_CODE) {
            delay((until - System.currentTimeMillis()).coerceAtLeast(0))
            show = true
        }
    }
    if (!show) return
    val colors = MorganTheme.colors
    AlertDialog(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        onDismissRequest = { manager.later(release) },
        properties = DialogProperties(dismissOnBackPress = !release.mandatory, dismissOnClickOutside = !release.mandatory),
        containerColor = colors.surfaceElevated,
        title = { Text(if (release.mandatory) "Update required" else "Update available", color = colors.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Morgan v${release.name}", color = colors.primary, style = MaterialTheme.typography.titleMedium)
                Text(release.notes.ifBlank { "Download the new version of Morgan." }, color = colors.textPrimary)
            }
        },
        confirmButton = { DownloadButton("Update Now", release.apk) },
        dismissButton = { if (!release.mandatory) TextButton(onClick = { manager.later(release) }) { Text("Later") } }
    )
}
