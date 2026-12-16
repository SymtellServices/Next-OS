package com.symtell.nex

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
internal fun NexusPanel(ctx: Context) {
    var status by remember { mutableStateOf(bridgeStatus()) }
    var output by remember { mutableStateOf("") }
    var command by remember { mutableStateOf<String?>(null) }
    var pkg by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val packages = remember {
        ctx.packageManager
            .queryIntentActivities(
                android.content
                    .Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER),
                0,
            )
            .map { it.activityInfo.packageName }
            .distinct()
            .sorted()
    }
    LaunchedEffect(Unit) {
        while (true) {
            status = bridgeStatus()
            delay(5000)
        }
    }
    LaunchedEffect(command) {
        val c = command ?: return@LaunchedEffect
        output = "Working…"
        output =
            withContext(Dispatchers.IO) {
                runCatching {
                        shell(
                            when (c) {
                                "identity" -> arrayOf("id")
                                "memory" -> arrayOf("cat", "/proc/meminfo")
                                "network" -> arrayOf("ip", "addr")
                                "package" -> arrayOf("dumpsys", "package", pkg)
                                "privacy" -> arrayOf("cmd", "appops", "get", pkg)
                                "stop" -> arrayOf("am", "force-stop", pkg)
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
        Text("SHIZUKU / $status")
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
        Text("Diagnostics and confirmed system actions", fontSize = 16.sp)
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
        OutlinedTextField(
            pkg,
            { pkg = it },
            label = { Text("Application package") },
            singleLine = true,
        )
        Text(
            packages.filter { it.contains(pkg, true) }.take(6).joinToString("\n"),
            fontSize = 11.sp,
        )
        val valid = pkg in packages && pkg != ctx.packageName && pkg != "moe.shizuku.privileged.api"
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
        TextButton(
            onClick = { confirm = true },
            enabled = valid && command == null && status.startsWith("Authorized"),
        ) {
            Text("Force stop application")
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
        Text(output, fontSize = 11.sp)
    }
}
