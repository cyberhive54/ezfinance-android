package com.ezfinance.app.ui.feature.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.capture.CURATED_FINANCE_APPS
import com.ezfinance.app.data.capture.CaptureAppFilterStore
import com.ezfinance.app.data.capture.CapturePreferences
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.data.capture.FINANCE_APP_GROUPS
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Guided AutoCapture setup: permissions → capture sources → notification apps → alerts/rules. */
@Composable
fun AutoCaptureSettingsScreen(
    modifier: Modifier = Modifier,
    onOpenCaptureRules: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val prefs = remember(context) { CapturePrefs(context) }
    val state by prefs.preferences.collectAsState(CapturePreferences())
    val scope = rememberCoroutineScope()
    var permissionNote by remember { mutableStateOf<String?>(null) }
    val smsGranted = permissionGranted(context, android.Manifest.permission.READ_SMS) &&
        permissionGranted(context, android.Manifest.permission.RECEIVE_SMS)
    val notificationAccess = notificationListenerEnabled(context)
    val alertsGranted = permissionGranted(context, android.Manifest.permission.POST_NOTIFICATIONS)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val read = result[android.Manifest.permission.READ_SMS] == true
        val receive = result[android.Manifest.permission.RECEIVE_SMS] == true
        permissionNote = if (read && receive) {
            "SMS permission granted. Turn on the capture sources below."
        } else {
            "SMS permission not fully granted — live SMS needs Receive SMS and inbox scan needs Read SMS."
        }
    }
    val alertsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionNote = if (granted) {
            "Alert notifications allowed."
        } else {
            "Alert notifications denied — payments still appear in Inbox."
        }
    }

    SettingsList(modifier) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Text(
                    text = "AutoCapture setup",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Detected SMS and UPI/bank notifications are staged locally in Inbox for your approval. Nothing is booked as a transaction until you approve it, and parsing stays on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { AppleSectionHeader(title = "Step 1 · Permissions") }
        item {
            SettingsInsetCard {
                PermissionStatusRow(
                    label = "SMS access",
                    granted = smsGranted,
                    grantedLabel = "Granted",
                    actionLabel = if (smsGranted) null else "Grant SMS permission",
                    onAction = {
                        permissionLauncher.launch(
                            arrayOf(
                                android.Manifest.permission.READ_SMS,
                                android.Manifest.permission.RECEIVE_SMS,
                            ),
                        )
                    },
                )
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                PermissionStatusRow(
                    label = "Notification access",
                    granted = notificationAccess,
                    grantedLabel = "Access on",
                    actionLabel = if (notificationAccess) null else "Allow notification access",
                    onAction = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                PermissionStatusRow(
                    label = "Alert notifications",
                    granted = alertsGranted,
                    grantedLabel = "Allowed",
                    actionLabel = if (alertsGranted) null else "Allow notifications",
                    onAction = { alertsLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
                )
                permissionNote?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = colors.accentStrong)
                }
            }
        }
        item { AppleSectionHeader(title = "Step 2 · Capture sources") }
        item {
            SettingsInsetCard {
                ToggleRow(
                    label = "SMS inbox scan",
                    checked = state.smsBackfillEnabled,
                    subtitle = "Backward scan of historical bank/UPI SMS from Inbox → Scan SMS inbox.",
                ) { scope.launch { prefs.setSmsBackfillEnabled(it) } }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Live SMS detection",
                    checked = state.liveSmsEnabled,
                    subtitle = "Capture new bank/UPI SMS as they arrive on this phone.",
                ) { scope.launch { prefs.setLiveSmsEnabled(it) } }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "App notification detection",
                    checked = state.notificationListenerEnabled,
                    subtitle = "Read notifications only from the allowlisted apps below.",
                ) { scope.launch { prefs.setNotificationListenerEnabled(it) } }
            }
        }
        item { AppleSectionHeader(title = "Step 3 · Notification apps") }
        item {
            NotificationAppsAdvancedCard(masterOn = state.notificationListenerEnabled)
        }
        item { AppleSectionHeader(title = "Alerts & mapping rules") }
        item {
            SettingsInsetCard {
                ToggleRow(
                    label = "New detected transaction alerts",
                    checked = state.newTransactionPushEnabled,
                    subtitle = "Notify when live SMS or notification capture detects a payment. Tap the alert to review it.",
                ) { scope.launch { prefs.setNewTransactionPushEnabled(it) } }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Balance mismatch alerts",
                    checked = state.balanceMismatchPushEnabled,
                    subtitle = "Alert when latest SMS balance differs from your wallet balance.",
                ) { scope.launch { prefs.setBalanceMismatchPushEnabled(it) } }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                SettingsPickerRow(
                    label = "Manage capture rules",
                    value = "Bank, merchant & people",
                    onClick = onOpenCaptureRules,
                    modifier = Modifier.testTag("manage_capture_rules_row"),
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    val colors = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            AppleStatusPill(
                text = if (granted) grantedLabel else "Needed",
                color = if (granted) colors.success else colors.warning,
                backgroundColor = if (granted) colors.success.copy(alpha = 0.14f) else colors.warning.copy(alpha = 0.14f),
            )
        }
        if (!granted && actionLabel != null) {
            Spacer(Modifier.height(6.dp))
            AppleSecondaryButton(actionLabel, onClick = onAction)
        }
    }
}

private fun isAppInstalled(context: Context, packageName: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

private fun installedAppLabel(
    context: Context,
    packageName: String,
    fallback: String,
): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(fallback)

private data class PickerApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
)

private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int = 96): ImageBitmap? = runCatching {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        val src = drawable.bitmap
        if (src.width <= sizePx * 2 && src.height <= sizePx * 2) {
            return@runCatching src.asImageBitmap()
        }
        return@runCatching Bitmap.createScaledBitmap(src, sizePx, sizePx, true).asImageBitmap()
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    bmp.asImageBitmap()
}.getOrNull()

private fun loadLaunchableApps(context: Context): List<PickerApp> {
    val pm = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrDefault(emptyList())
    val seen = LinkedHashMap<String, PickerApp>()
    for (info in resolved) {
        val pkg = info.activityInfo?.packageName ?: continue
        if (pkg == context.packageName || seen.containsKey(pkg)) continue
        val label = runCatching { info.loadLabel(pm).toString().trim() }
            .getOrDefault(pkg)
            .ifBlank { pkg }
        val icon = runCatching { info.loadIcon(pm)?.let { drawableToImageBitmap(it) } }.getOrNull()
        seen[pkg] = PickerApp(packageName = pkg, label = label, icon = icon)
    }
    return seen.values.sortedBy { it.label.lowercase() }
}

@Composable
private fun NotificationAppsAdvancedCard(masterOn: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val filterStore = remember(context) { CaptureAppFilterStore(context) }
    val enabled by filterStore.enabledPackages.collectAsState(initial = emptySet())
    val custom by filterStore.customPackages.collectAsState(initial = emptySet())
    var showPicker by remember { mutableStateOf(false) }
    val installedCurated = remember(context) {
        CURATED_FINANCE_APPS.filter { isAppInstalled(context, it.packageName) }
    }
    val listenerOn = remember(context) { notificationListenerEnabled(context) }

    SettingsInsetCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Heard apps",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            AppleStatusPill(
                text = if (listenerOn) "Access on" else "Access off",
                color = if (listenerOn) colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                backgroundColor = if (listenerOn) colors.success.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (listenerOn) {
                "Only apps enabled below are heard — everything else is ignored."
            } else {
                "Allow notification access above, then enable the payment apps you want to hear."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!masterOn) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Turn on App notification detection above to start hearing these apps.",
                style = MaterialTheme.typography.labelMedium,
                color = colors.warning,
            )
        }
        if (installedCurated.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleSecondaryButton(
                    text = "Enable all",
                    onClick = {
                        scope.launch { filterStore.setAppsEnabled(installedCurated.map { it.packageName }, true) }
                    },
                    modifier = Modifier.weight(1f),
                )
                AppleSecondaryButton(
                    text = "Disable all",
                    onClick = {
                        scope.launch { filterStore.setAppsEnabled(installedCurated.map { it.packageName }, false) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        FINANCE_APP_GROUPS.forEach { group ->
            val apps = installedCurated.filter { it.group == group }
            if (apps.isNotEmpty()) {
                val pkgs = apps.map { it.packageName }
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    label = group,
                    checked = pkgs.all { it in enabled },
                    subtitle = "${apps.count { it.packageName in enabled }} of ${apps.size} on",
                ) { on -> scope.launch { filterStore.setAppsEnabled(pkgs, on) } }
                apps.forEach { app ->
                    SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                    ToggleRow(
                        label = installedAppLabel(context, app.packageName, app.fallbackLabel),
                        checked = app.packageName in enabled,
                        subtitle = app.packageName,
                    ) { on -> scope.launch { filterStore.setAppEnabled(app.packageName, on) } }
                }
            }
        }
        if (custom.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Custom apps",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            custom.sorted().forEach { pkg ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        ToggleRow(
                            label = installedAppLabel(context, pkg, pkg),
                            checked = pkg in enabled,
                            subtitle = pkg,
                        ) { on -> scope.launch { filterStore.setAppEnabled(pkg, on) } }
                    }
                }
                Pressable(onClick = { scope.launch { filterStore.removeCustomPackage(pkg) } }) {
                    Text(
                        "Remove ${installedAppLabel(context, pkg, pkg)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.destructive,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        AppleSecondaryButton(
            text = "Add from installed apps",
            onClick = { showPicker = true },
            modifier = Modifier.testTag("add_installed_apps_button"),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Select one or more installed apps. Unselected apps are never read.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showPicker) {
        val alreadyAdded = remember(custom, installedCurated) {
            custom + installedCurated.map { it.packageName }.toSet()
        }
        AddAppPickerSheet(
            alreadyAdded = alreadyAdded,
            onDismiss = { showPicker = false },
            onAddMultiple = { pkgs ->
                scope.launch { filterStore.addCustomPackages(pkgs) }
                showPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAppPickerSheet(
    alreadyAdded: Set<String>,
    onDismiss: () -> Unit,
    onAddMultiple: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<PickerApp>?>(null) }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(context) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }

    val filtered = remember(query, apps) {
        val list = apps.orEmpty()
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) list else list.filter {
            it.label.lowercase().contains(needle) || it.packageName.lowercase().contains(needle)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            AppleSheetHeader(title = "Select installed apps", onClose = onDismiss)
            EZField("Search apps", query, { query = it })
            Spacer(Modifier.height(10.dp))

            when {
                apps == null -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.accent,
                        )
                    }
                }
                filtered.isEmpty() -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (query.isBlank()) "No launchable apps found." else "No matching apps for \"$query\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    SettingsCardGroup {
                        LazyColumn(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                        ) {
                            items(filtered, key = { it.packageName }) { app ->
                                val isAdded = app.packageName in alreadyAdded
                                val isSelected = app.packageName in selectedPackages
                                Pressable(
                                    enabled = !isAdded,
                                    onClick = {
                                        selectedPackages = if (isSelected) {
                                            selectedPackages - app.packageName
                                        } else {
                                            selectedPackages + app.packageName
                                        }
                                    },
                                    modifier = Modifier.testTag("picker_app_${app.packageName}"),
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .background(
                                                if (isSelected) colors.accentSoft.copy(alpha = 0.55f)
                                                else scheme.surface,
                                            )
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (app.icon != null) {
                                            Image(
                                                bitmap = app.icon,
                                                contentDescription = app.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp)),
                                            )
                                        } else {
                                            Box(
                                                Modifier
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(scheme.surfaceVariant),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    Icons.Filled.Notifications,
                                                    contentDescription = null,
                                                    tint = scheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = app.label,
                                                fontSize = 14.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isAdded) scheme.onSurfaceVariant else scheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = app.packageName,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        if (isAdded) {
                                            AppleStatusPill(
                                                text = "Added",
                                                color = scheme.onSurfaceVariant,
                                                backgroundColor = scheme.surfaceVariant,
                                            )
                                        } else {
                                            Box(
                                                Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) colors.accent else scheme.surface)
                                                    .border(
                                                        width = 1.5.dp,
                                                        color = if (isSelected) colors.accent else scheme.outlineVariant,
                                                        shape = CircleShape,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        Icons.Filled.Check,
                                                        contentDescription = "Selected",
                                                        tint = scheme.onPrimary,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                SettingsDivider(startInset = 54.dp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            EZButton(
                text = when (selectedPackages.size) {
                    0 -> "Select apps to add"
                    1 -> "Add 1 app"
                    else -> "Add ${selectedPackages.size} apps"
                },
                enabled = selectedPackages.isNotEmpty(),
                onClick = { onAddMultiple(selectedPackages) },
                modifier = Modifier.testTag("confirm_add_installed_apps_button"),
            )
        }
    }
}
