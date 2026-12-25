package com.ezfinance.app.ui.feature.groups

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Full-screen **Claim your name** screen for new joinees (NO dock, NO app header):
 * - Respects the group's `oldRecordsPolicy` (`"all"`, `"own"`, `"after_join"`).
 * - For unmapped placeholder members, lets the joining device map an existing person slot
 *   to their local identity so past balances attach cleanly without duplicating people.
 */
@Composable
fun ClaimNameScreen(
    groupId: String,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    var summary by remember { mutableStateOf<GroupSummary?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var selectedMemberId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) } // null = join as new
    var displayName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalSyncStore.identity().displayName.ifBlank { "You" }) }
    var isBusy by remember { mutableStateOf(false) }

    val profile = remember(groupId) { LocalSyncStore.profile(groupId) }
    val policy = profile?.oldRecordsPolicy ?: "all"

    LaunchedEffect(groupId, localRetry) {
        isLoading = true
        GroupsRepository().load()
            .onSuccess { list ->
                val found = list.firstOrNull { it.id == groupId }
                summary = found
                loadError = if (found == null) "This group could not be found." else null
            }
            .onFailure { err ->
                loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load group details."
            }
        isLoading = false
    }

    val placeholders = remember(summary) {
        summary?.members.orEmpty().filter { it.status == "placeholder" }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("claim_name_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Claim your name",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
        }

        if (isLoading) {
            Box(Modifier.padding(spacing.pageMargin)) { EZSkeleton(rows = 4) }
        } else if (loadError != null || summary == null) {
            Box(Modifier.padding(spacing.pageMargin)) {
                EZErrorState(
                    message = loadError ?: "Could not load group details.",
                    onRetry = { localRetry += 1 },
                )
            }
        } else {
            val g = summary!!
            val policyExplain = when (policy) {
                "own" -> "This group keeps old records scoped to your own history. Pick your name below to link your existing balance."
                "after_join" -> "New joinees start fresh after joining. Enter your display name to join ${g.name}."
                else -> "Pick your name if someone already added you, or join as someone new to see the full group history."
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "intro") {
                    Text(policyExplain, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }

                item(key = "display_name") {
                    AppleGroupedCard {
                        EZField(
                            label = "Your name in this group",
                            value = displayName,
                            onValueChange = { displayName = it },
                            placeholder = "e.g. Ashish",
                            modifier = Modifier.fillMaxWidth().testTag("claim_name_input"),
                        )
                    }
                }

                if (placeholders.isNotEmpty() && policy != "after_join") {
                    item(key = "pick_hdr") {
                        Text(
                            "Already listed in ${g.name}?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    item(key = "pick_list") {
                        AppleGroupedCard {
                            Column {
                                placeholders.forEachIndexed { idx, m ->
                                    val selected = selectedMemberId == m.id
                                    val memberNet = g.memberNets.firstOrNull {
                                        it.memberId == (m.userId ?: m.id) && it.currency == g.currency
                                    }?.amount ?: 0.0
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedMemberId = m.id
                                                if (m.displayName.isNotBlank()) displayName = m.displayName
                                            }
                                            .testTag("claim_member_${m.id}")
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        SharedAvatarCircle(name = m.displayName, sizeDp = 40)
                                        Column(Modifier.weight(1f)) {
                                            Text(m.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (abs(memberNet) <= 0.01) "Settled up"
                                                else if (memberNet > 0) "Gets back ${sharedMoney(g.currency, memberNet)}"
                                                else "Owes ${sharedMoney(g.currency, abs(memberNet))}",
                                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                        if (selected) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = colors.success, modifier = Modifier.size(22.dp))
                                        } else {
                                            Box(
                                                Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .border(1.5.dp, scheme.outline, CircleShape),
                                            )
                                        }
                                    }
                                    if (idx < placeholders.lastIndex) AppleHairlineDivider(startInset = 52.dp)
                                }

                                AppleHairlineDivider()
                                val joinFresh = selectedMemberId == null
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedMemberId = null }
                                        .testTag("claim_join_new_option")
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("+", fontWeight = FontWeight.Bold, color = colors.accentStrong)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("I'm new here — start fresh", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text("Keep existing placeholder slots separate", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    }
                                    if (joinFresh) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = colors.success, modifier = Modifier.size(22.dp))
                                    } else {
                                        Box(
                                            Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .border(1.5.dp, scheme.outline, CircleShape),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.background)
                    .padding(horizontal = spacing.pageMargin, vertical = 14.dp),
            ) {
                EZButton(
                    text = if (isBusy) "Saving…" else if (selectedMemberId != null) "Claim & continue" else "Continue to group",
                    enabled = !isBusy && displayName.trim().isNotBlank(),
                    onClick = {
                        if (isBusy) return@EZButton
                        val cleanName = displayName.trim()
                        if (cleanName.isBlank()) return@EZButton
                        val targetId = selectedMemberId
                        isBusy = true
                        scope.launch {
                            if (targetId != null) {
                                GroupsRepository().claimPlaceholder(
                                    groupId = groupId,
                                    groupMemberId = targetId,
                                    rawClaimToken = null,
                                    displayName = cleanName,
                                ).onSuccess {
                                    LocalSyncStore.updateDisplayName(cleanName)
                                    Toast.makeText(context, "Claimed $cleanName", Toast.LENGTH_SHORT).show()
                                    isBusy = false
                                    onDone()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Could not claim name", Toast.LENGTH_SHORT).show()
                                    isBusy = false
                                }
                            } else {
                                LocalSyncStore.updateDisplayName(cleanName)
                                isBusy = false
                                onDone()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("claim_name_confirm_button"),
                )
            }
        }
    }
}
