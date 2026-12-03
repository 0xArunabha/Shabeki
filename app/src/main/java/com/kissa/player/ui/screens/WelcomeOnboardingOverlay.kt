package com.kissa.player.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.TasteInterest
import com.kissa.player.ui.components.TastePickerSectionList
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily

@Composable
fun WelcomeOnboardingOverlay(
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onImportBooks: () -> Unit,
    onOpenBackupSettings: () -> Unit,
    onFinish: () -> Unit,
    initialSelectedIds: Set<String> = TasteInterest.DEFAULT_SELECTED_IDS,
    onSaveTastePreferences: (Set<String>) -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var step by remember { mutableIntStateOf(0) }
    var pickedTastes by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }

    BackHandler(enabled = step > 0) {
        step = 0
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            // Top bar: Shabeki serif wordmark & "Skip for now"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Shabeki",
                        fontFamily = NewsreaderFamily,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp,
                        color = colors.onSurface
                    )
                    Text(
                        text = "${step + 1} / 2",
                        style = typo.monoMicro,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }

                Text(
                    text = "Skip for now",
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Skip for now") { onFinish() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // Middle content
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "onboardingStep",
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp)
            ) { page ->
                if (page == 0) {
                    OnboardingPageTastes(
                        selectedIds = pickedTastes,
                        onToggleInterest = { id ->
                            pickedTastes = if (id in pickedTastes) pickedTastes - id else pickedTastes + id
                        }
                    )
                } else {
                    OnboardingPageDeviceSetup(
                        hasAudioPermission = hasAudioPermission,
                        onRequestAudioPermission = onRequestAudioPermission,
                        onImportBooks = onImportBooks,
                        onOpenBackupSettings = {
                            onFinish()
                            onOpenBackupSettings()
                        }
                    )
                }
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
            Spacer(Modifier.height(12.dp))

            // Sticky footer summary + action CTA
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (step == 0) {
                        "${pickedTastes.size} picked · Saved only on this phone. Edit anytime."
                    } else {
                        "Everything in Shabeki works offline first. Change settings anytime."
                    },
                    style = typo.body.copy(fontSize = 12.5.sp),
                    color = colors.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        Box(
                            modifier = Modifier
                                .kissaTactilePress(pressedScale = 0.96f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button, onClickLabel = "Back to interests") {
                                    step = 0
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Back",
                                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .kissaTactilePress(pressedScale = 0.97f, enableHaptic = true)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.primary)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (step == 0) "Build my Home" else "Enter Shabeki"
                            ) {
                                if (step == 0) {
                                    onSaveTastePreferences(pickedTastes)
                                    step = 1
                                } else {
                                    onFinish()
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (step == 0) "Build my Home" else "Enter Shabeki",
                            style = typo.bodyMedium.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageTastes(
    selectedIds: Set<String>,
    onToggleInterest: (String) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "What do you like?",
                style = typo.crateDisplay.copy(fontSize = 28.sp),
                color = colors.onSurface
            )
            Text(
                text = "Your Listening Room and Reading Room start tuned around the genres and languages you pick.",
                style = typo.body.copy(fontSize = 14.sp),
                color = colors.onSurfaceVariant
            )
        }

        TastePickerSectionList(
            selectedIds = selectedIds,
            onToggleInterest = onToggleInterest
        )
    }
}

@Composable
private fun OnboardingPageDeviceSetup(
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onImportBooks: () -> Unit,
    onOpenBackupSettings: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Your files on this phone",
                style = typo.crateDisplay.copy(fontSize = 26.sp),
                color = colors.onSurface
            )
            Text(
                text = "Optional: connect songs or books already saved on your phone, or restore an earlier Shabeki backup.",
                style = typo.body.copy(fontSize = 14.sp),
                color = colors.onSurfaceVariant
            )
        }

        // Local Music access card
        OnboardingActionCard(
            icon = {
                Icon(
                    imageVector = if (hasAudioPermission) Icons.Rounded.CheckCircle else Icons.Outlined.LibraryMusic,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(21.dp)
                )
            },
            title = if (hasAudioPermission) "Device music folder ready" else "Local music folders",
            body = if (hasAudioPermission) {
                "Shabeki can read FLAC, MP3, and WAV folders on this phone offline."
            } else {
                "Allow audio access to scan music folders already on your device."
            },
            actionLabel = if (hasAudioPermission) null else "Allow audio access",
            onAction = onRequestAudioPermission
        )

        // EPUB / TXT import card
        OnboardingActionCard(
            icon = {
                Icon(
                    imageVector = Icons.Outlined.FileOpen,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(21.dp)
                )
            },
            title = "Import EPUB or TXT books",
            body = "Bring books from Files or WhatsApp into your Reading Room.",
            actionLabel = "Pick .epub / .txt file",
            onAction = onImportBooks
        )

        // Backup & Restore card
        OnboardingActionCard(
            icon = {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(21.dp)
                )
            },
            title = "Restore a Shabeki backup",
            body = "Already exported a JSON backup? Load playlists, books, highlights, and logbook history.",
            actionLabel = "Open Backup & Restore",
            onAction = onOpenBackupSettings
        )
    }
}

@Composable
private fun OnboardingActionCard(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = typo.bodyMedium.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                Text(
                    text = body,
                    style = typo.body.copy(fontSize = 12.5.sp),
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .kissaTactilePress(pressedScale = 0.97f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary
                )
            }
        }
    }
}
