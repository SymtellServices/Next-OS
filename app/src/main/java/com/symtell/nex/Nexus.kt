package com.symtell.nex

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private fun bridgeStatus(): String =
    runCatching {
            if (!Shizuku.pingBinder()) "Service offline"
            else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED)
                "Authorized / UID ${Shizuku.getUid()}"
            else "Authorization required"
        }
        .getOrDefault("Service unavailable")

// Shizuku 13.1.5 exposes the legacy process API through reflection; failure is reported, never
// simulated.
private fun shell(args: Array<String>): String {
    require(
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    )
    val method =
        Shizuku::class
            .java
            .getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
    method.isAccessible = true
    val process = method.invoke(null, args, null, null) as Process
    return try {
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val code = process.waitFor()
        "Exit $code\n$output"
    } finally {
        process.destroy()
    }
}

@Composable
internal fun bridgeState(visible: Boolean): String {
    var status by remember(visible) { mutableStateOf(bridgeStatus()) }
    if (visible)
        DisposableEffect(Unit) {
            val received = Shizuku.OnBinderReceivedListener { status = bridgeStatus() }
            val lost = Shizuku.OnBinderDeadListener { status = "Service offline" }
            val permission =
                Shizuku.OnRequestPermissionResultListener { _, _ -> status = bridgeStatus() }
            Shizuku.addBinderReceivedListenerSticky(received)
            Shizuku.addBinderDeadListener(lost)
            Shizuku.addRequestPermissionResultListener(permission)
            onDispose {
                Shizuku.removeBinderReceivedListener(received)
                Shizuku.removeBinderDeadListener(lost)
                Shizuku.removeRequestPermissionResultListener(permission)
            }
        }
    return status
}

@Composable
internal fun NexusPanel(ctx: Context, visible: Boolean, apps: List<LibraryApp>) {
    var tab by remember { mutableIntStateOf(0) }
    val status = bridgeState(visible)
    var output by remember { mutableStateOf("") }
    var command by remember { mutableStateOf<String?>(null) }
    var pkg by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val packages =
        remember(apps) {
            val hidden = LibraryStore(ctx).hidden()
            apps.filterNot { it.id in hidden }.associate { it.pkg to it.label }
        }
    LaunchedEffect(command) {
        val c = command ?: return@LaunchedEffect
        val target = pkg
        output = "Working…"
        output =
            withContext(Dispatchers.IO) {
                runCatching {
                        shell(
                            when (c) {
                                "identity" -> arrayOf("id")
                                "memory" -> arrayOf("cat", "/proc/meminfo")
                                "network" -> arrayOf("ip", "addr")
                                "package" -> arrayOf("dumpsys", "package", target)
                                "privacy" -> arrayOf("cmd", "appops", "get", target)
                                "stop" -> arrayOf("am", "force-stop", target)
                                else -> error("Unknown command")
                            }
                        )
                    }
                    .getOrElse { "Unavailable: ${it.cause?.message ?: it.message}" }
            }
        command = null
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexCard {
            Section("Shizuku")
            Text(status, color = if (status.startsWith("Authorized")) Mint else Mist)
            Caption("Optional system access. The launcher works without it.")
        }
        if (status == "Authorization required")
            Button(
                onClick = {
                    runCatching { Shizuku.requestPermission(41) }
                        .onFailure { output = it.message.orEmpty() }
                },
                enabled = status == "Authorization required",
            ) {
                Text("Authorize advanced access")
            }
        NexTabs(listOf("Diagnostics", "Applications"), tab) {
            if (command == null) {
                tab = it
                output = ""
            }
        }
        if (tab == 0) {
            Section("Read-only diagnostics")
            listOf(
                    "identity" to "Shell identity",
                    "memory" to "Memory diagnostics",
                    "network" to "Network interfaces",
                )
                .forEach { (c, l) ->
                    OutlinedButton(
                        onClick = { command = c },
                        enabled = command == null && status.startsWith("Authorized"),
                    ) {
                        Text(l)
                    }
                }
        } else {
            Section("Manage application")
            OutlinedTextField(
                pkg,
                { pkg = it },
                enabled = command == null,
                label = { Text("Application name or package") },
                singleLine = true,
            )
            packages
                .filter { (id, name) -> id.contains(pkg, true) || name.contains(pkg, true) }
                .entries
                .take(6)
                .forEach { (id, name) -> LinkRow(name, id) { if (command == null) pkg = id } }
            val valid =
                pkg in packages && pkg != ctx.packageName && pkg != "moe.shizuku.privileged.api"
            Row {
                TextButton(
                    onClick = { command = "package" },
                    enabled = valid && command == null && status.startsWith("Authorized"),
                ) {
                    Text("Inspect")
                }
                TextButton(
                    onClick = { command = "privacy" },
                    enabled = valid && command == null && status.startsWith("Authorized"),
                ) {
                    Text("AppOps")
                }
            }
            Section("System actions", Amber)
            TextButton(
                onClick = { confirm = true },
                enabled = valid && command == null && status.startsWith("Authorized"),
            ) {
                Text(
                    "Force stop application",
                    color = if (valid && status.startsWith("Authorized")) Amber else Mist,
                )
            }
            if (confirm)
                AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Force stop $pkg?") },
                    text = {
                        Text(
                            "This may interrupt notifications and background work until the app is reopened."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirm = false
                                command = "stop"
                            }
                        ) {
                            Text("Force stop")
                        }
                    },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                )
        }
        if (output.isNotEmpty())
            NexCard {
                Text(
                    output,
                    Modifier.horizontalScroll(rememberScrollState()),
                    fontFamily = Mono,
                    fontSize = 13.sp,
                )
            }
    }
}
