package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri
import com.ezfinance.app.R
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.CloudIcon
import com.ezfinance.app.ui.common.Pressable

data class LicenceEntry(
    val name: String,
    val version: String,
    val spdx: String,
    val summary: String,
    val fullTextKey: String? = null,
)

internal val LICENCE_ENTRIES: List<LicenceEntry> = listOf(
    LicenceEntry("AndroidX Activity Compose", "1.12.2", "Apache-2.0", "Compose activity hosts and recreation/view-model glue.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Compose BOM", "2026.11.01", "Apache-2.0", "Version alignment platform for Compose artifacts.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Compose UI", "via Compose BOM", "Apache-2.0", "Recomposition runtime, graphics, text and tooling support.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Core KTX", "1.13.1", "Apache-2.0", "Kotlin extensions for AndroidX Core.", fullTextKey = "apache"),
    LicenceEntry("AndroidX DataStore Preferences", "1.3.0", "Apache-2.0", "Typed on-device preferences storage.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Glance", "1.2.0", "Apache-2.0", "Home-screen widget toolkit.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Lifecycle ViewModel Compose", "2.11.1", "Apache-2.0", "ViewModel integration for Compose screens.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Material3", "via Compose BOM", "Apache-2.0", "Material Design 3 components and shapes.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Material Icons Core", "via Compose BOM", "Apache-2.0", "Core Material icon set.", fullTextKey = "apache"),
    LicenceEntry("AndroidSVG", "1.4", "Apache-2.0", "Renders bundled SVG avatar markup to bitmaps on-device.", fullTextKey = "apache"),
    LicenceEntry("AndroidX Navigation Compose", "2.10.2", "Apache-2.0", "Compose navigation host and back-stack handling.", fullTextKey = "apache"),
    LicenceEntry("DiceBear avatar styles (Thumbs, Lorelei, Notionists, Shape Face)", "CC0 1.0", "CC0-1.0", "Bundled avatar style definitions dedicated to the public domain."),
    LicenceEntry("DiceBear Kotlin core", "0.1.0", "MIT", "Offline SVG avatar engine (Copyright Florian K\u00f6rner).", fullTextKey = "mit"),
    LicenceEntry("Kyant Backdrop", "2.0.1", "Apache-2.0", "Liquid-glass backdrop rendering for dock and chrome.", fullTextKey = "apache"),
    LicenceEntry("Kyant Shapes", "1.2.0", "Apache-2.0", "Shape primitives used by Liquid Glass surfaces.", fullTextKey = "apache"),
    LicenceEntry("Kotlinx Coroutines", "via AndroidX lifecycle", "Apache-2.0", "Structured concurrency runtime.", fullTextKey = "apache"),
    LicenceEntry("Kotlinx Serialization JSON", "1.13.0", "Apache-2.0", "JSON encoding/decoding for local records.", fullTextKey = "apache"),
    LicenceEntry("Tess-Two (Tesseract OCR)", "9.1.0", "Apache-2.0", "Open-source offline OCR engine used by receipt and screenshot scanning.", fullTextKey = "apache"),
    LicenceEntry("Tesseract eng traineddata", "tessdata_fast", "Apache-2.0", "Bundled English OCR model from the Tesseract tessdata_fast repository.", fullTextKey = "apache"),
)

private const val MIT_FULL_TEXT = """MIT License

Copyright (c) Jan Tennert
Copyright (c) 2026 Florian Körner (DiceBear Kotlin)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE."""

private fun fullTextFor(key: String?, apacheText: String): String? = when (key) {
    "apache" -> apacheText.takeIf { it.isNotBlank() }
    "mit" -> MIT_FULL_TEXT
    else -> null
}

/** Licences sub-screen: grouped expandable third-party notices with SPDX status pills. */
@Composable
fun LicencesSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apacheText = remember(context) {
        runCatching {
            context.resources.openRawResource(R.raw.apache_2_0).bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    var expanded by remember { mutableStateOf<String?>(null) }
    val entries = remember {
        (PlatformRuntime.backendOrNull()?.licenceEntries ?: LICENCE_ENTRIES)
            .sortedBy { it.name.lowercase() }
    }

    SettingsList(modifier) {
        item {
            SettingsFootnote("EZfinance is built with the open-source libraries below.")
        }
        item {
            SettingsCardGroup {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) SettingsDivider(startInset = 64.dp)
                    val isOpen = expanded == entry.name
                    Pressable(onClick = { expanded = if (isOpen) null else entry.name }) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SettingsTextTile(profileInitials(entry.name))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${entry.name} · ${entry.version}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                AppleStatusPill(
                                    text = entry.spdx,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }
                            Text(
                                if (isOpen) "−" else "+",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                    }
                    if (isOpen) {
                        Column(Modifier.padding(start = 64.dp, end = 16.dp, bottom = 14.dp)) {
                            Text(
                                entry.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            fullTextFor(entry.fullTextKey, apacheText)?.let { full ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    full,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            SettingsInsetCard {
                AppleListRow(
                    title = "View licences on website",
                    subtitle = "Full licence texts and notices",
                    leading = { AppleIconBadge(icon = CloudIcon) },
                    showChevron = true,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/cyberhive54/ezfinance-android"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("licences_website"),
                )
            }
        }
        item {
            SettingsFootnote("Full licence texts ship inside the app and in the NOTICE file of the public repository.")
        }
    }
}
