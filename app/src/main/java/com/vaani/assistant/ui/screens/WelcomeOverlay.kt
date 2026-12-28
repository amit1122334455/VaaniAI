package com.vaani.assistant.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.components.CuteAmbientBackground
import com.vaani.assistant.ui.components.StudioBrandMark
import com.vaani.assistant.ui.components.StudioSectionHeader
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.components.studioCard
import com.vaani.assistant.ui.theme.VaaniColors

/**
 * Clean Apple / Notion Porcelain Studio first-launch welcome experience.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeOverlay(
    selectedCharacter: CharacterId,
    selectedTheme: AppThemeId,
    backgroundStyle: BackgroundStyle,
    onSelectCharacter: (CharacterId) -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onRequestPermissions: (Array<String>) -> Unit,
    onStart: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        CuteAmbientBackground(style = backgroundStyle)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StudioBrandMark(size = 38.dp, accent = VaaniColors.DustyRed)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${selectedCharacter.displayName} Studio",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = VaaniColors.Bone
                )
            }

            Spacer(Modifier.height(18.dp))

            // Hero preview card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .studioCard(cornerRadius = 28.dp, elevation = 14.dp)
                    .padding(vertical = 22.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VaaniAvatar3D(
                    emotion = AvatarEmotion.HAPPY,
                    voicePhase = VoicePhase.IDLE,
                    mouthAmplitude = 0f,
                    listeningRms = 0f,
                    characterId = selectedCharacter,
                    size = 200.dp
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Meet ${selectedCharacter.displayName}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = VaaniColors.Bone
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Your expressive voice AI companion & phone studio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VaaniColors.Muted
                )
            }

            Spacer(Modifier.height(20.dp))
            StudioSectionHeader("Choose Character")
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CharacterId.entries.forEach { ch ->
                    val active = ch == selectedCharacter
                    Column(
                        modifier = Modifier
                            .studioCard(
                                cornerRadius = 16.dp,
                                elevation = if (active) 10.dp else 4.dp,
                                surfaceColor = if (active) VaaniColors.DustyRedSoft else VaaniColors.Surface,
                                borderColor = if (active) VaaniColors.DustyRed else VaaniColors.BorderSubtle
                            )
                            .springClickable { onSelectCharacter(ch) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(ch.displayName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.Bone)
                        Text(ch.subtitle, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = VaaniColors.Muted)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            StudioSectionHeader("Studio Palette")
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AppThemeId.entries.take(6).forEach { t ->
                    val active = t == selectedTheme
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(t.surfaceHex))
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) Color(t.accentHex) else Color(t.borderHex),
                                shape = CircleShape
                            )
                            .springClickable { onSelectTheme(t) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(t.accentHex)))
                        Spacer(Modifier.width(6.dp))
                        Text(t.displayName, style = MaterialTheme.typography.labelMedium, color = Color(t.primaryHex))
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .studioCard(cornerRadius = 16.dp, elevation = 4.dp, surfaceColor = VaaniColors.SurfaceElevated)
                    .springClickable {
                        val perms = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            add(Manifest.permission.READ_CONTACTS)
                            add(Manifest.permission.CALL_PHONE)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        onRequestPermissions(perms)
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Allow Mic & Basic Permissions (1 Tap)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.Bone)
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(VaaniColors.DustyRed)
                    .springClickable(onClick = onStart)
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Launch ${selectedCharacter.displayName} Studio  →",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}
