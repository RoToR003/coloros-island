package com.pluginisland.bridge

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BridgeTheme {
                BridgeApp(resumeTick)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
    }
}

@Composable
private fun BridgeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) {
        darkColorScheme(
            primary = Color(0xFF2AABEE),
            secondary = Color(0xFFAF52DE),
            background = Color(0xFF0B1016),
            surface = Color(0xFF111821),
            surfaceVariant = Color(0xFF1A2430),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF1F8FD8),
            secondary = Color(0xFF8E44CC),
            background = Color(0xFFF7FAFD),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFEAF1F8),
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

private data class SystemStatus(
    val notificationGranted: Boolean,
    val listenerConnected: Boolean,
    val promotedAllowed: Boolean,
    val batteryExempt: Boolean,
)

private fun readStatus(context: Context): SystemStatus {
    val notificationGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
    val listenerConnected = NotificationManagerCompat.getEnabledListenerPackages(context)
        .contains(context.packageName)
    val nm = context.getSystemService(NotificationManager::class.java)
    val promotedAllowed = nm?.canPostPromotedNotifications() == true
    val powerManager = context.getSystemService(PowerManager::class.java)
    val batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    return SystemStatus(notificationGranted, listenerConnected, promotedAllowed, batteryExempt)
}

@Composable
private fun BridgeApp(resumeTick: Int) {
    var showDocs by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (showDocs) {
            DocsScreen(onBack = { showDocs = false })
        } else {
            MainScreen(resumeTick = resumeTick, onOpenDocs = { showDocs = true })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(resumeTick: Int, onOpenDocs: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { BridgePreferences(context) }
    var settings by remember { mutableStateOf(prefs.snapshot()) }
    var permissionTick by remember { mutableIntStateOf(0) }
    var diagTick by remember { mutableIntStateOf(0) }
    val status = remember(resumeTick, permissionTick) { readStatus(context) }
    val diagLog = remember(resumeTick, diagTick) { BridgeEventLog.read(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        permissionTick += 1
    }

    fun apply(update: (BridgePreferences) -> Unit) {
        update(prefs)
        settings = prefs.snapshot()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    TextButton(onClick = onOpenDocs) {
                        Text(stringResource(R.string.docs))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(stringResource(R.string.status_header))

            StatusCard(
                title = stringResource(R.string.notif_perm_title),
                ok = status.notificationGranted,
                okText = stringResource(R.string.notif_perm_ok),
                missingText = stringResource(R.string.notif_perm_missing),
                description = stringResource(R.string.notif_perm_desc),
                buttonText = if (status.notificationGranted) null else stringResource(R.string.btn_grant),
                onButtonClick = {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
            )
            StatusCard(
                title = stringResource(R.string.listener_title),
                ok = status.listenerConnected,
                okText = stringResource(R.string.listener_ok),
                missingText = stringResource(R.string.listener_missing),
                description = stringResource(R.string.listener_desc),
                buttonText = stringResource(R.string.btn_open),
                onButtonClick = { openNotificationListenerSettings(context) },
            )
            StatusCard(
                title = stringResource(R.string.promoted_title),
                ok = status.promotedAllowed,
                okText = stringResource(R.string.promoted_ok),
                missingText = stringResource(R.string.promoted_missing),
                description = stringResource(R.string.promoted_desc),
                buttonText = stringResource(R.string.btn_open),
                onButtonClick = { openPromotedSettings(context) },
            )
            StatusCard(
                title = stringResource(R.string.battery_title),
                ok = status.batteryExempt,
                okText = stringResource(R.string.battery_ok),
                missingText = stringResource(R.string.battery_missing),
                description = stringResource(R.string.battery_desc),
                buttonText = if (status.batteryExempt) null else stringResource(R.string.btn_allow_battery),
                onButtonClick = { requestIgnoreBatteryOptimizations(context) },
            )

            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SectionTitle(stringResource(R.string.settings_header))

            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.enable_bridge),
                    subtitle = stringResource(R.string.enable_bridge_sub),
                    checked = settings.enabled,
                    onCheckedChange = { value -> apply { it.setEnabled(value) } },
                )
            }

            SectionTitle(stringResource(R.string.filter_header))
            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.allow_ayugram),
                    subtitle = null,
                    checked = settings.allowAyugram,
                    onCheckedChange = { value -> apply { it.setAllowAyugram(value) } },
                )
                HorizontalDivider()
                SwitchRow(
                    title = stringResource(R.string.allow_exteragram),
                    subtitle = null,
                    checked = settings.allowExteragram,
                    onCheckedChange = { value -> apply { it.setAllowExteragram(value) } },
                )
                HorizontalDivider()
                SwitchRow(
                    title = stringResource(R.string.allow_any_contract),
                    subtitle = stringResource(R.string.allow_any_contract_sub),
                    checked = settings.allowAnyContract,
                    onCheckedChange = { value -> apply { it.setAllowAnyContract(value) } },
                )
                HorizontalDivider()
                SwitchRow(
                    title = stringResource(R.string.mirror_generic),
                    subtitle = stringResource(R.string.mirror_generic_sub),
                    checked = settings.mirrorGeneric,
                    onCheckedChange = { value -> apply { it.setMirrorGeneric(value) } },
                )
            }

            SectionTitle(stringResource(R.string.test_header))
            SettingsCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.test_card),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.test_card_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = {
                            TestCardController.start(context)
                            Toast.makeText(
                                context,
                                R.string.toast_test_started,
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.test_card))
                    }
                }
            }

            SectionTitle(stringResource(R.string.diag_header))
            SettingsCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.diag_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = diagLog.ifBlank { stringResource(R.string.diag_empty) },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { diagTick += 1 },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.diag_refresh))
                        }
                        OutlinedButton(
                            onClick = {
                                BridgeEventLog.clear(context)
                                diagTick += 1
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.diag_clear))
                        }
                    }
                }
            }

            SectionTitle(stringResource(R.string.docs_header))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDocs),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.docs_button),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.docs_button_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(content = content)
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StatusCard(
    title: String,
    ok: Boolean,
    okText: String,
    missingText: String,
    description: String,
    buttonText: String?,
    onButtonClick: () -> Unit,
) {
    val green = Color(0xFF34C759)
    val amber = Color(0xFFFF9F0A)
    val accent = if (ok) green else amber
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (ok) okText else missingText,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (buttonText != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onButtonClick,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(buttonText)
                }
            }
        }
    }
}

private data class ContractField(val key: String, val type: String, val purpose: String)

private val CONTRACT_FIELDS = listOf(
    ContractField("island.contract_version", "int", "1 — identifies a structured Live Island payload"),
    ContractField("island.id", "String", "Stable logical card ID (one notification ID per card)"),
    ContractField("island.mode", "String", "progress | indeterminate | timer | status | done | cancel"),
    ContractField("island.title", "String", "Exact primary heading, rendered verbatim"),
    ContractField("island.subtitle", "String", "Optional secondary line, rendered verbatim"),
    ContractField("island.chip", "String", "Exact short chip text for the status bar / pill"),
    ContractField("island.progress", "int", "0..100 (ignored for indeterminate / status)"),
    ContractField("island.max", "int", "Maximum progress value (default 100)"),
    ContractField("island.color", "int", "ARGB accent color"),
    ContractField("island.ongoing", "boolean", "Ongoing flag for the promoted card"),
    ContractField("island.auto_hide_ms", "long", "Optional timeout after completion (0 = source managed)"),
    ContractField("island.keep_actions", "boolean", "Forward all source actions verbatim (up to 3)"),
    ContractField("island.source_label", "String", "Optional short source app label"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val uriHandler = LocalUriHandler.current
    val releasesUrl = stringResource(R.string.about_releases_url)
    val sourceUrl = stringResource(R.string.about_source_url)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.about_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            SectionTitle(stringResource(R.string.about_required_header))
            SettingsCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (field in CONTRACT_FIELDS) {
                        Column {
                            Text(
                                text = field.key,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${field.type} — ${field.purpose}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            SectionTitle(stringResource(R.string.about_rules_header))
            SettingsCard {
                Text(
                    text = stringResource(R.string.about_rules),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }

            SectionTitle(stringResource(R.string.about_releases_header))
            Text(
                text = stringResource(R.string.about_releases_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching { uriHandler.openUri(releasesUrl) }
                    },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Text(
                    text = releasesUrl,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                )
            }

            SectionTitle(stringResource(R.string.about_source_header))
            Text(
                text = stringResource(R.string.about_source_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching { uriHandler.openUri(sourceUrl) }
                    },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Text(
                    text = sourceUrl,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun openNotificationListenerSettings(context: Context) {
    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure { openAppDetails(context) }
}

private fun openPromotedSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure { openAppDetails(context) }
}

private fun requestIgnoreBatteryOptimizations(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(direct) }.onFailure {
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(list) }.onFailure { openAppDetails(context) }
    }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
