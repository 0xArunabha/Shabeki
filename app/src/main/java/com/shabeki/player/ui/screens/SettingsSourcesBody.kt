package com.shabeki.player.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography

@Composable
internal fun SettingsSourcesBody(
    opdsFeeds: List<OpdsFeedConfig>,
    navidromeConfig: NavidromeConfig,
    navidromeStatusMessage: String?,
    onAddOpdsFeed: (String, String) -> Unit,
    onToggleOpdsFeed: (String, Boolean) -> Unit,
    onRemoveOpdsFeed: (String) -> Unit,
    onSaveNavidrome: (NavidromeConfig) -> Unit,
    onTestNavidrome: (NavidromeConfig) -> Unit,
    scrobbleConfig: ScrobbleConfig = ScrobbleConfig(),
    scrobbleStatusMessage: String? = null,
    pendingScrobbleCount: Int = 0,
    onSaveScrobble: (ScrobbleConfig) -> Unit = {},
    onTestScrobble: (ScrobbleConfig) -> Unit = {},
    onFlushScrobbles: () -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    var feedTitle by remember { mutableStateOf("") }
    var feedUrl by remember { mutableStateOf("") }

    var ndUrl by remember(navidromeConfig.serverUrl) { mutableStateOf(navidromeConfig.serverUrl) }
    var ndUser by remember(navidromeConfig.username) { mutableStateOf(navidromeConfig.username) }
    var ndPass by remember(navidromeConfig.password) { mutableStateOf(navidromeConfig.password) }
    var ndEnabled by remember(navidromeConfig.enabled) { mutableStateOf(navidromeConfig.enabled) }

    var scEnabled by remember(scrobbleConfig.enabled) { mutableStateOf(scrobbleConfig.enabled) }
    var lbToken by remember(scrobbleConfig.listenBrainzToken) { mutableStateOf(scrobbleConfig.listenBrainzToken) }
    var lfmKey by remember(scrobbleConfig.lastFmApiKey) { mutableStateOf(scrobbleConfig.lastFmApiKey) }
    var lfmSecret by remember(scrobbleConfig.lastFmSecret) { mutableStateOf(scrobbleConfig.lastFmSecret) }
    var lfmSk by remember(scrobbleConfig.lastFmSessionKey) { mutableStateOf(scrobbleConfig.lastFmSessionKey) }

    val entrance = rememberPageEntrance()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // OPDS Library Feeds
        item {
            Column(
                modifier = Modifier
                    .pageEntrance(entrance, 0)
                    .fillMaxWidth()
                    .animateContentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Book catalogs", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                Text(
                    text = "Add open OPDS book feeds, like Standard Ebooks or Calibre.",
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )

                opdsFeeds.forEach { feed ->
                    ShabekiLedgerDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = feed.title,
                                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = feed.url,
                                style = typo.monoMicro.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (feed.enabled) colors.primary else colors.surfaceContainer)
                                .clickable(
                                    role = Role.Switch,
                                    onClickLabel = if (feed.enabled) "Disable ${feed.title}" else "Enable ${feed.title}"
                                ) { onToggleOpdsFeed(feed.id, !feed.enabled) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (feed.enabled) "On" else "Off",
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = if (feed.enabled) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                        if (!feed.isPreset) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Remove ${feed.title}") {
                                        onRemoveOpdsFeed(feed.id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ShabekiIcons.DeleteOutline,
                                    contentDescription = "Remove ${feed.title}",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                ShabekiLedgerDivider()
                Text("Add catalog", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.outline)
                SettingsFieldBox(
                    value = feedTitle,
                    onValueChange = { feedTitle = it },
                    placeholder = "Catalog name"
                )
                SettingsFieldBox(
                    value = feedUrl,
                    onValueChange = { feedUrl = it },
                    placeholder = "https://example.org/feeds/opds"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary)
                        .clickable(role = Role.Button, onClickLabel = "Add OPDS feed") {
                            onAddOpdsFeed(feedTitle, feedUrl)
                            feedTitle = ""
                            feedUrl = ""
                        }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(ShabekiIcons.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add catalog", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                }
            }
        }

        // Navidrome / Subsonic Server
        item {
            Column(
                modifier = Modifier
                    .pageEntrance(entrance, 1)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Navidrome or Subsonic server", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                        Text(
                            text = "Play songs from your own music library.",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (ndEnabled) colors.primary else colors.surfaceContainer)
                            .clickable(
                                role = Role.Switch,
                                onClickLabel = if (ndEnabled) "Disable Navidrome" else "Enable Navidrome"
                            ) {
                                ndEnabled = !ndEnabled
                                onSaveNavidrome(
                                    NavidromeConfig(ndUrl, ndUser, ndPass, ndEnabled)
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (ndEnabled) "On" else "Off",
                            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = if (ndEnabled) colors.onPrimary else colors.onSurfaceVariant
                        )
                    }
                }

                SettingsFieldBox(
                    value = ndUrl,
                    onValueChange = { ndUrl = it },
                    placeholder = "Server URL"
                )
                SettingsFieldBox(
                    value = ndUser,
                    onValueChange = { ndUser = it },
                    placeholder = "Username"
                )
                SettingsFieldBox(
                    value = ndPass,
                    onValueChange = { ndPass = it },
                    placeholder = "Password",
                    isPassword = true
                )
                Text(
                    text = "Your password stays on this phone.",
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )

                if (!navidromeStatusMessage.isNullOrBlank()) {
                    val isErr = navidromeStatusMessage.startsWith("Failed")
                    Text(
                        text = navidromeStatusMessage,
                        style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        color = if (isErr) colors.error else colors.primary
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary)
                            .clickable(role = Role.Button, onClickLabel = "Save Navidrome configuration") {
                                ndEnabled = true
                                onSaveNavidrome(NavidromeConfig(ndUrl, ndUser, ndPass, enabled = true))
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Save", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = "Test Navidrome connection") {
                                onTestNavidrome(NavidromeConfig(ndUrl, ndUser, ndPass, enabled = ndEnabled))
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Test connection", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    }
                }
            }
        }

        // Scrobbling (Optional, Off by Default)
        item {
            Column(
                modifier = Modifier
                    .pageEntrance(entrance, 2)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Scrobbling", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                        Text(
                            text = "Send played songs to ListenBrainz or Last.fm.",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (scEnabled) colors.primary else colors.surfaceContainer)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (scEnabled) "Disable scrobbling" else "Enable scrobbling"
                            ) {
                                val next = !scEnabled
                                scEnabled = next
                                onSaveScrobble(ScrobbleConfig(next, lbToken, lfmKey, lfmSecret, lfmSk))
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (scEnabled) "On" else "Off",
                            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = if (scEnabled) colors.onPrimary else colors.onSurfaceVariant
                        )
                    }
                }

                SettingsFieldBox(
                    value = lbToken,
                    onValueChange = { lbToken = it },
                    placeholder = "ListenBrainz token",
                    isPassword = true
                )
                SettingsFieldBox(
                    value = lfmKey,
                    onValueChange = { lfmKey = it },
                    placeholder = "Last.fm API key"
                )
                SettingsFieldBox(
                    value = lfmSecret,
                    onValueChange = { lfmSecret = it },
                    placeholder = "Last.fm secret",
                    isPassword = true
                )
                SettingsFieldBox(
                    value = lfmSk,
                    onValueChange = { lfmSk = it },
                    placeholder = "Last.fm session key",
                    isPassword = true
                )
                Text(
                    text = "Your keys stay on this phone.",
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )

                if (!scrobbleStatusMessage.isNullOrBlank()) {
                    val isErr = scrobbleStatusMessage.startsWith("Failed")
                    Text(
                        text = scrobbleStatusMessage,
                        style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        color = if (isErr) colors.error else colors.primary
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary)
                            .clickable(role = Role.Button, onClickLabel = "Save scrobble settings") {
                                onSaveScrobble(ScrobbleConfig(scEnabled, lbToken, lfmKey, lfmSecret, lfmSk))
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Save", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = "Test scrobble connection") {
                                onTestScrobble(ScrobbleConfig(scEnabled, lbToken, lfmKey, lfmSecret, lfmSk))
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Test", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    }
                    if (pendingScrobbleCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.primary)
                                .clickable(role = Role.Button, onClickLabel = "Send $pendingScrobbleCount pending scrobbles") {
                                    onFlushScrobbles()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("Send ($pendingScrobbleCount)", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsFieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean = false
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = typo.body,
                color = colors.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = typo.body.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
