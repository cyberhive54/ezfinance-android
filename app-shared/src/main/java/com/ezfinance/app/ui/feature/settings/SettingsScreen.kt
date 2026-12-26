package com.ezfinance.app.ui.feature.settings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.capture.CapturePreferences
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.BellIcon
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.common.CloudIcon
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FlagIcon
import com.ezfinance.app.ui.common.GlobeIcon
import com.ezfinance.app.ui.common.InboxTrayIcon
import com.ezfinance.app.ui.common.InfoCircleIcon
import com.ezfinance.app.ui.common.KeyIcon
import com.ezfinance.app.ui.common.LayersIcon
import com.ezfinance.app.ui.common.LockIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.common.SlidersIcon
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.common.SpeakerIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.formatPreferencesOf
import com.ezfinance.app.ui.feature.auth.AuthScreen
import com.ezfinance.app.ui.feature.auth.LocalAuthLauncher
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.LocalEntitlement
import com.ezfinance.app.ui.feature.pro.ProSettingsCard
import com.ezfinance.app.ui.feature.pro.entitlementDetail
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.theme.parseDockShape
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Apple iOS-styled Settings hub: rounded search field, scrollable group filter pills,
 * Profile & Storage summary hero card (with onboarding display name & local photo),
 * grouped inset sections with status pills, and centered confirmation modal for Sign out.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    var confirmSignOut by remember { mutableStateOf(false) }
    var showRelaysSheet by remember { mutableStateOf(false) }
    var showIdentityDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val capturePrefs = remember(context) { CapturePrefs(context) }
    val capture by capturePrefs.preferences.collectAsState(CapturePreferences())
    val cloudPrefs by OfflineRuntime.preferences.collectAsState()
    val localStats by OfflineRuntime.stats.collectAsState()
    val authSession by PlatformRuntime.authSession().collectAsState()
    val authLauncher = LocalAuthLauncher.current

    val resolvedProfileName = state.theme.displayName.ifBlank { state.profileName }
    val localAvatarPath = state.theme.localAvatarPath
    var avatarBitmap by remember(localAvatarPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(localAvatarPath) {
        avatarBitmap = if (localAvatarPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val file = File(localAvatarPath)
                if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() else null
            }
        }
    }

    val format = formatPreferencesOf(state.theme)
    val dockLabel = parseDockMaterial(state.theme.dockMaterial).label
    val dockShapeLabel = parseDockShape(state.theme.dockShape).label
    val thickness = state.theme.munimEdgeThicknessDp.let {
        if (it == it.toInt().toFloat()) it.toInt().toString() else "%.1f".format(Locale.US, it)
    }
    val online = PlatformRuntime.isOnlineAvailable()
    val isCloud = OfflineRuntime.isCloudModeEnabled()
    val isSignedIn = authSession != null
    val signedInEmail = authSession?.email
    val sections = if (online) SETTINGS_SECTIONS_ONLINE else SETTINGS_SECTIONS
    val entitlementSnapshot = LocalEntitlement.current
    val entitlementAccess = LocalEffectiveAccess.current

    fun subtitleFor(section: SettingsSectionDef): String = when (section.id) {
        "account" -> if (isSignedIn) {
            signedInEmail?.takeIf { it.isNotBlank() } ?: "Signed in"
        } else {
            "Sign in or create an account"
        }
        "pro" -> entitlementDetail(entitlementAccess, entitlementSnapshot, isSignedIn)
        "profile" -> when {
            resolvedProfileName.isNotBlank() && state.profileEmail.isNotBlank() ->
                "$resolvedProfileName · ${state.profileEmail}"
            resolvedProfileName.isNotBlank() -> "$resolvedProfileName · On-device profile"
            state.profileEmail.isNotBlank() -> state.profileEmail
            else -> "Name and on-device photo"
        }
        "appearance" -> "${
            state.theme.palette.name.lowercase().replaceFirstChar { it.uppercase() }
        } · ${state.theme.mode.name.lowercase().replaceFirstChar { it.uppercase() }}"
        "formatting" -> "${format.defaultCurrency} · ${format.numberLocale} · ${format.timezone}"
        "setup" -> "Walk through first-run steps again"
        "sound" -> if (state.theme.hapticsEnabled) "Haptics on" else "Haptics off"
        "dock" -> "$dockLabel · $dockShapeLabel"
        "import" -> "CSV import to personal or ledger"
        "export-backup" -> "Backup snapshots & Start fresh wipe"
        "cloud-sync" -> {
            if (!online) {
                "Saved on your phone - ${localStats.totalRecords} local records"
            } else if (isCloud) {
                val pending = localStats.pendingSyncCount
                if (pending > 0) "Supabase SQL - $pending pending sync" else "Supabase SQL - Connected"
            } else {
                "Saved on your phone - ${localStats.totalRecords} local records"
            }
        }
        "exchange" -> state.exchangeSummary ?: "Daily reference rates"
        "notifications" -> "AutoCapture alerts & inbox toggles"
        "notifications_inbox" -> "Support replies & EZfinance announcements"
        "autocapture" -> "SMS scan ${yn(capture.smsBackfillEnabled)} · live SMS ${yn(capture.liveSmsEnabled)}"
        "capture_rules" -> "Bank maps · merchant categories · people"
        "munim" -> if (state.theme.munimEnabled) "On — edges ${thickness}dp × ${state.theme.munimEdgeHeightDp.toInt()}dp" else "Off — set up your AI key"
        "security" -> if (online) "Cloud sign-in & password controls" else "App lock and local privacy controls"
        "privacy" -> "PIN lock · biometrics · security questions"
        "permissions" -> permissionSummary(context)
        "help" -> if (online) "FAQ & support" else "FAQ & offline guide"
        "support_center" -> "Threads, replies & new requests"
        "request" -> "Bug reports & feature requests"
        "guide" -> if (online) "Navigation, features & Supabase outline" else "Navigation, features & privacy"
        "updates" -> "Check GitHub Releases for newer builds"
        "about" -> "v${com.ezfinance.app.BuildConfig.VERSION_NAME} · Privacy policy & licences"
        else -> ""
    }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            AppleSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search settings…",
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val options = listOf("All") + SETTINGS_GROUPS
                options.forEach { option ->
                    val selected = option == group
                    Pressable(onClick = { group = option }) {
                        Box(
                            Modifier
                                .heightIn(min = 36.dp)
                                .clip(Capsule())
                                .background(
                                    if (selected) colors.accent else MaterialTheme.colorScheme.surface,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    shape = Capsule(),
                                )
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (query.isNotBlank()) {
            val results = searchSettingsIn(query, sections)
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { SettingsGroupLabel("Locations") }
                if (results.isEmpty()) {
                    item {
                        SettingsInsetCard {
                            Text(
                                "No settings match “${query.trim()}”.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    item {
                        SettingsCardGroup {
                            results.forEachIndexed { index, result ->
                                if (index > 0) SettingsDivider(startInset = 64.dp)
                                val section = sections.firstOrNull { it.title == result.sectionTitle }
                                SettingsNavRow(
                                    title = result.itemLabel ?: result.sectionTitle,
                                    subtitle = if (result.itemLabel != null) {
                                        "${result.sectionTitle} · ${section?.group.orEmpty()}"
                                    } else {
                                        section?.let { subtitleFor(it) }.orEmpty()
                                    },
                                    tile = { SectionTile(section?.id.orEmpty(), resolvedProfileName) },
                                    chipText = if (result.itemLabel == null) section?.statusBadge else null,
                                    onClick = { onOpenSection(result.route) },
                                )
                            }
                        }
                    }
                }
                item {
                    SettingsFootnote("Search covers sections and items inside them.")
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (group == "All") {
                    item(key = "apple-settings-hero") {
                        SettingsProfileHeroCard(
                            profileName = resolvedProfileName.ifBlank { "EZfinance Wallet" },
                            profileEmail = state.profileEmail.ifBlank {
                                signedInEmail?.takeIf { it.isNotBlank() }
                                    ?: if (isCloud) "Cloud sync active" else "Saved privately on your phone"
                            },
                            avatarBitmap = avatarBitmap,
                            isCloud = isCloud,
                            localRecords = localStats.totalRecords,
                            pendingSync = localStats.pendingSyncCount,
                            onOpenProfile = { onOpenSection(Routes.SETTINGS_PROFILE) },
                            onOpenStorage = { onOpenSection(Routes.SETTINGS_CLOUD_SYNC) },
                        )
                    }
                    if (online && !isSignedIn) {
                        item(key = "account-sign-in-card") {
                            SettingsSignInCard(onSignIn = { authLauncher(AuthScreen.SIGN_IN) })
                        }
                    }
                    item(key = "pro-settings-card") {
                        ProSettingsCard(
                            snapshot = entitlementSnapshot,
                            access = entitlementAccess,
                            signedIn = isSignedIn,
                            onClick = { onOpenSection(Routes.SETTINGS_PRO) },
                        )
                    }
                    item(key = "sync-identity-shortcuts") {
                        val syncState by com.ezfinance.app.data.sync.LocalSyncStore.state.collectAsState()
                        val relayCount by com.ezfinance.app.data.sync.NostrRelayPool.connectedRelayCount.collectAsState()
                        val liveCount = syncState.profiles.values.count { it.isLive }
                        SettingsCardGroup {
                            SettingsNavRow(
                                title = if (online) "Online sync" else "Group sync",
                                tile = { SectionTile("cloud-sync", "Sync") },
                                subtitle = if (!online) {
                                    "Offline groups only - saved on this device"
                                } else {
                                    when {
                                        relayCount > 0 -> "Connected - Private & encrypted - $liveCount online"
                                        liveCount > 0 -> "$liveCount online group(s) - tap to sync"
                                        else -> "Private & encrypted - tap to manage"
                                    }
                                },
                                onClick = { showRelaysSheet = true },
                            )
                            SettingsDivider(startInset = 64.dp)
                            SettingsNavRow(
                                title = "Your sync ID",
                                subtitle = "${syncState.identity.displayName} · ID ${syncState.identity.npub.take(10)}…",
                                tile = { SectionTile("profile", syncState.identity.displayName) },
                                onClick = { showIdentityDialog = true },
                            )
                        }
                    }
                }

                SETTINGS_GROUPS
                    .filter { group == "All" || it == group }
                    .forEach { groupName ->
                        val groupSections = sections.filter { it.group == groupName }
                        if (groupSections.isNotEmpty()) {
                            item(key = "label-$groupName") { SettingsGroupLabel(groupName) }
                            item(key = "group-$groupName") {
                                SettingsCardGroup {
                                    groupSections.forEachIndexed { index, section ->
                                        if (index > 0) SettingsDivider(startInset = 64.dp)
                                        SettingsNavRow(
                                            title = section.title,
                                            subtitle = subtitleFor(section),
                                            tile = { SectionTile(section.id, resolvedProfileName) },
                                            chipText = section.statusBadge ?: if (section.deferred) "Later" else null,
                                            onClick = if (section.deferred) null else { { onOpenSection(section.route) } },
                                        )
                                    }
                                }
                            }
                        }
                    }
                if (group == "All" && isSignedIn) {
                    item(key = "signout") {
                        SettingsSignOutRow(onClick = { confirmSignOut = true })
                    }
                }
            }
        }
    }

    if (confirmSignOut && isSignedIn) {
        AppleConfirmModal(
            title = "Sign out?",
            message = "Your data stays safe on this phone. Signing out clears your cloud session and Munim AI key.",
            confirmLabel = "Sign out",
            destructive = true,
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }

    if (showRelaysSheet) {
        com.ezfinance.app.ui.feature.shared.RelaysSheet(
            onDismiss = { showRelaysSheet = false },
        )
    }

    if (showIdentityDialog) {
        com.ezfinance.app.ui.feature.shared.SharedIdentityDialog(
            onDismiss = { showIdentityDialog = false },
            onOpenBackupSettings = { onOpenSection(Routes.SETTINGS_EXPORT_BACKUP) },
        )
    }
}

@Composable
private fun AppleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = "Search settings",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(LocalAppColors.current.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Pressable(onClick = { onQueryChange("") }) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSignInCard(
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    AppleHeroCard(
        modifier = modifier.testTag("settings_sign_in_card"),
        accentColor = colors.accent,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleIconBadge(
                icon = CloudIcon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 42.dp,
                iconSize = 21.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Sign in to EZfinance",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Use online groups, Pro purchases and cloud sync. Local-only bookkeeping stays free.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        EZButton(
            text = "Sign in or create account",
            onClick = onSignIn,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_sign_in_button"),
        )
    }
}

@Composable
private fun SettingsProfileHeroCard(
    profileName: String,
    profileEmail: String,
    avatarBitmap: Bitmap?,
    isCloud: Boolean,
    localRecords: Int,
    pendingSync: Int,
    onOpenProfile: () -> Unit,
    onOpenStorage: () -> Unit,
) {
    val colors = LocalAppColors.current
    AppleHeroCard(accentColor = colors.accent) {
        Pressable(onClick = onOpenProfile, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap.asImageBitmap(),
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp),
                        )
                    } else {
                        Text(
                            text = profileInitials(profileName),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.accentStrong,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = profileName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = profileEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open profile",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Pressable(onClick = onOpenStorage, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .border(
                        0.75.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(14.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SettingsIconTile(
                    icon = CloudIcon,
                    tint = if (isCloud) colors.accentStrong else colors.success,
                    containerColor = if (isCloud) colors.accentSoft else colors.success.copy(alpha = 0.14f),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (isCloud) "Cloud sync" else "Saved on your phone",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$localRecords local records stored on device",
                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppleStatusPill(
                    text = if (pendingSync > 0) "$pendingSync queued" else if (isCloud) "Cloud" else "Local",
                    color = if (isCloud) colors.accentStrong else colors.success,
                    backgroundColor = if (isCloud) colors.accentSoft else colors.success.copy(alpha = 0.14f),
                )
            }
        }
    }
}

private fun yn(on: Boolean): String = if (on) "on" else "off"

/** Apple Settings icon badges with curated semantic tints. */
@Composable
private fun SectionTile(sectionId: String, profileName: String) {
    val colors = LocalAppColors.current
    val successSoft = colors.success.copy(alpha = 0.14f)
    val warnSoft = colors.warning.copy(alpha = 0.14f)
    val errorSoft = colors.destructive.copy(alpha = 0.12f)
    when (sectionId) {
        "account" -> SettingsIconTile(
            CloudIcon,
            "Account & Sign in",
            tint = colors.accentStrong,
            containerColor = colors.accentSoft,
        )
        "pro" -> SettingsIconTile(
            SparkleIcon,
            "EZfinance Pro",
            tint = colors.accentStrong,
            containerColor = colors.accentSoft,
        )
        "profile" -> SettingsTextTile(profileInitials(profileName.ifBlank { "Profile" }))
        "appearance" -> SettingsIconTile(LayersIcon, "Appearance")
        "formatting" -> SettingsIconTile(SlidersIcon, "Formatting")
        "setup" -> SettingsIconTile(ClockIcon, "Setup")
        "sound" -> SettingsIconTile(SpeakerIcon, "Sound & Haptics")
        "dock" -> SettingsIconTile(LayersIcon, "Dock & Glass")
        "cloud-sync" -> SettingsIconTile(
            CloudIcon,
            "Storage & Cloud Sync",
            tint = colors.success,
            containerColor = successSoft,
        )
        "categories" -> SettingsIconTile(TagIcon, "Categories", tint = colors.warning, containerColor = warnSoft)
        "priorities" -> SettingsIconTile(FlagIcon, "Priorities", tint = colors.warning, containerColor = warnSoft)
        "exchange" -> SettingsIconTile(GlobeIcon, "Exchange rates", tint = colors.success, containerColor = successSoft)
        "import" -> SettingsIconTile(InboxTrayIcon, "Import")
        "export-backup" -> SettingsIconTile(InboxTrayIcon, "Export & Backup")
        "notifications" -> SettingsIconTile(BellIcon, "Notifications", tint = colors.destructive, containerColor = errorSoft)
        "notifications_inbox" -> SettingsIconTile(BellIcon, "Notification inbox", tint = colors.destructive, containerColor = errorSoft)
        "autocapture" -> SettingsIconTile(ReceiptIcon, "AutoCapture")
        "capture_rules" -> SettingsIconTile(SlidersIcon, "Capture Rules")
        "munim" -> SettingsIconTile(SparkleIcon, "Munim AI")
        "security" -> SettingsIconTile(LockIcon, "Security")
        "privacy" -> SettingsIconTile(ShieldIcon, "Privacy & Lock", tint = colors.success, containerColor = successSoft)
        "permissions" -> SettingsIconTile(KeyIcon, "Permissions")
        "help" -> SettingsIconTile(InfoCircleIcon, "Help Centre")
        "support_center" -> SettingsIconTile(InfoCircleIcon, "Support Centre")
        "request" -> SettingsIconTile(EditIcon, "Request Centre")
        "guide" -> SettingsIconTile(GlobeIcon, "App Guide")
        "about" -> SettingsIconTile(InfoCircleIcon, "About")
        "updates" -> SettingsIconTile(CloudIcon, "Updates")
        else -> SettingsTextTile("EZ")
    }
}
