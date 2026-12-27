package com.vaani.assistant.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.components.CuteAmbientBackground
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.theme.VaaniColors
import com.vaani.assistant.data.model.BackgroundStyle

/**
 * Friend-ready first-launch welcome setup: pick your favorite companion (of 4),
 * choose a cool color theme, grant basic permissions in 1 tap, and start instantly!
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            VaaniAvatar3D(
                emotion = AvatarEmotion.HAPPY,
                voicePhase = VoicePhase.IDLE,
                mouthAmplitude = 0f,
                listeningRms = 0f,
                characterId = selectedCharacter,
                size = 176.dp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Welcome to ${selectedCharacter.displayName} AI",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = VaaniColors.Bone
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Apna companion aur color theme choose karo — sab 100% smooth & ready!",
                style = MaterialTheme.typography.bodyMedium,
                color = VaaniColors.Muted
            )

            Spacer(Modifier.height(22.dp))
            Text("CHOOSE CHARACTER", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CharacterId.entries.forEach { ch ->
                    val active = ch == selectedCharacter
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (active) VaaniColors.DustyRed else VaaniColors.Border, RoundedCornerShape(12.dp))
                            .clickable { onSelectCharacter(ch) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(ch.displayName, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                        Text(ch.subtitle, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("CHOOSE THEME", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppThemeId.entries.forEach { t ->
                    val active = t == selectedTheme
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(t.surfaceHex))
                            .border(if (active) 1.5.dp else 1.dp, if (active) Color(t.accentHex) else Color(t.borderHex), RoundedCornerShape(10.dp))
                            .clickable { onSelectTheme(t) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(11.dp).clip(CircleShape).background(Color(t.accentHex)))
                        Spacer(Modifier.width(6.dp))
                        Text(t.displayName, style = MaterialTheme.typography.labelSmall, color = Color(t.primaryHex))
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.SurfaceElevated)
                    .border(1.dp, VaaniColors.Border, RoundedCornerShape(12.dp))
                    .clickable {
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
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Allow Mic & Basic Permissions (1 Tap)", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.Bone)
                    .clickable(onClick = onStart)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Start with ${selectedCharacter.displayName} →", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = VaaniColors.Background)
            }
        }
    }
}
