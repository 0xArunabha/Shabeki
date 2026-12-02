package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

@Composable
fun WelcomeOnboardingOverlay(
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onImportBooks: () -> Unit,
    onOpenBackupSettings: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var step by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header step badge & Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "WELCOME · 0${step + 1} / 03",
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = colors.primary
                )
                Text(
                    text = "Skip",
                    style = typo.bodyMedium.copy(fontSize = 14.sp),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Skip welcome tour") { onFinish() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // Middle content pager
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "onboardingStep",
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 18.dp)
            ) { page ->
                when (page) {
                    0 -> OnboardingPageRooms()
                    1 -> OnboardingPageImport(
                        hasAudioPermission = hasAudioPermission,
                        onRequestAudioPermission = onRequestAudioPermission,
                        onImportBooks = onImportBooks
                    )
                    else -> OnboardingPageBackup(onOpenBackupSettings = {
                        onFinish()
                        onOpenBackupSettings()
                    })
                }
            }

            // Bottom step dots & primary navigation buttons
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (idx == step) 18.dp else 7.dp, 7.dp)
                                .clip(CircleShape)
                                .background(if (idx == step) colors.primary else colors.outlineVariant)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (step > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Previous welcome step") {
                                    step = (step - 1).coerceAtLeast(0)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "BACK",
                                style = typo.uiMicro.copy(fontSize = 12.sp),
                                color = colors.onSurface
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primary)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (step < 2) "Next welcome step" else "Enter Shabeki"
                            ) {
                                if (step < 2) step++ else onFinish()
                            }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (step < 2) "CONTINUE" else "ENTER SHABEKI",
                            style = typo.uiMicro.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageRooms() {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Two quiet rooms under one roof.",
            style = typo.crateDisplay,
            color = colors.onSurface
        )
        Text(
            text = "Switch cleanly at the top between your Music Listening Room and your Dostoy Reading Room — both keep Home, Search, Library, and one shared Settings gear.",
            style = typo.body.copy(fontSize = 14.sp),
            color = colors.onSurfaceVariant
        )

        OnboardingFeatureCard(
            icon = { Icon(Icons.Outlined.Album, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp)) },
            title = "Listening Room · Shabeki",
            body = "Spin local FLAC & MP3 folders, YouTube Music, Internet Archive pressings, Navidrome, and lossless radio with ReplayGain, EQ, and optional vinyl crackle."
        )
        OnboardingFeatureCard(
            icon = { Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp)) },
            title = "Reading Room · Dostoy",
            body = "Read EPUB & TXT books in serif paper ink or listen to LibriVox audiobooks with smart rewind, highlights, dictionary lookup, and ambient music pairing."
        )
    }
}

@Composable
private fun OnboardingPageImport(
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onImportBooks: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Bring your own music and books.",
            style = typo.crateDisplay,
            color = colors.onSurface
        )
        Text(
            text = "Shabeki scans your device music only when you allow access, and imports any .epub or .txt file straight from Files or WhatsApp.",
            style = typo.body.copy(fontSize = 14.sp),
            color = colors.onSurfaceVariant
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLow)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (hasAudioPermission) Icons.Rounded.CheckCircle else Icons.Outlined.LibraryMusic,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasAudioPermission) "Device music folder ready" else "Local Music Access",
                        style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface
                    )
                    Text(
                        text = if (hasAudioPermission) "Shabeki can read your local audio library offline."
                        else "Allow audio permission now to load songs already on your phone.",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant
                    )
                }
            }
            if (!hasAudioPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary)
                        .clickable(role = Role.Button, onClickLabel = "Allow audio permission") {
                            onRequestAudioPermission()
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ALLOW AUDIO ACCESS",
                        style = typo.uiMicro.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = colors.onPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLow)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Import Books & Audiobooks",
                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = colors.onSurface
            )
            Text(
                text = "Tap below to pick .epub or .txt files now, or tap \"Open with Shabeki\" on any audio or book file later.",
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Import EPUB or TXT books") {
                        onImportBooks()
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "IMPORT .EPUB / .TXT FILE",
                    style = typo.uiMicro.copy(fontSize = 12.sp),
                    color = colors.primary
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageBackup(
    onOpenBackupSettings: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Keep backups & share with friends.",
            style = typo.crateDisplay,
            color = colors.onSurface
        )
        Text(
            text = "Your playlists, listening logbook, book shelf, highlights, and reading progress live locally on your phone.",
            style = typo.body.copy(fontSize = 14.sp),
            color = colors.onSurfaceVariant
        )

        OnboardingFeatureCard(
            icon = { Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp)) },
            title = "Settings -> Backup & Restore",
            body = "Export one compact JSON backup anytime before updating builds or switching phones. Playlists also export as small track-source files (no large audio binaries) to share with friends."
        )
        KissaLedgerDivider()
        Text(
            text = "Wi-Fi-only downloads start ON by default to protect mobile data. You can adjust downloads, cache limit, crash reports, and check your version under Settings.",
            style = typo.body.copy(fontSize = 13.sp),
            color = colors.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClickLabel = "Open backup settings") {
                    onOpenBackupSettings()
                }
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = "OPEN BACKUP & RESTORE NOW",
                style = typo.uiMicro.copy(fontSize = 12.sp),
                color = colors.primary
            )
        }
    }
}

@Composable
private fun OnboardingFeatureCard(
    icon: @Composable () -> Unit,
    title: String,
    body: String
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = colors.onSurface
            )
            Text(
                text = body,
                style = typo.body.copy(fontSize = 13.sp),
                color = colors.onSurfaceVariant
            )
        }
    }
}
