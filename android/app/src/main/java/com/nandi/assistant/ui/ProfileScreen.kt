package com.nandi.assistant.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.license.ActivationCode
import com.nandi.assistant.ui.components.InfoCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.theme.AppButtonShape
import com.nandi.assistant.ui.theme.NandiTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The brand purple, the same in both themes so the white letter stays readable. */
private val AvatarColor = Color(0xFF7A3CE0)

/** The first letter of the owner's name in a round badge. */
@Composable
fun ProfileAvatar(name: String?, size: Int) {
    Box(
        Modifier.size(size.dp).background(AvatarColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name?.trim()?.firstOrNull()?.uppercase() ?: "N",
            color = Color.White, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold
        )
    }
}

/** Who this phone is registered to and how long the plan runs. Everything comes from the activation code. */
@Composable
fun ProfileScreen(voice: VoiceViewModel, modifier: Modifier = Modifier) {
    val profile by voice.profile.collectAsStateWithLifecycle()
    val ownerName by voice.ownerName.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    // A renewal or a changed detail shows up as soon as the page is opened.
    LaunchedEffect(Unit) { voice.retryLicenseCheck() }

    val shown = profile
    val name = shown?.name ?: ownerName
    PageColumn(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ProfileAvatar(name, 76)
            Spacer(Modifier.height(8.dp))
            Text(name ?: "Your profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (shown == null) Text(
                "Plan details are not loaded yet. Connect to the internet and open this page again.",
                fontSize = 14.sp, color = NandiTextSecondary, textAlign = TextAlign.Center
            )
        }
        if (shown != null) {
            SettingsHeading("Plan")
            InfoCard(
                listOf(
                    "Plan" to shown.planName,
                    "Time left" to shown.timeLeft(System.currentTimeMillis()),
                    "Valid until" to (shown.validUntil?.let(::dayAndTime) ?: "No end date")
                )
            )
            SettingsHeading("Contact")
            InfoCard(
                listOf(
                    "Email" to (shown.contactEmail ?: "Not added"),
                    "Mobile number" to (shown.phone ?: "Not added")
                )
            )
            SettingsHeading("This phone")
            InfoCard(
                listOfNotNull(
                    "Activation code" to ActivationCode.display(shown.code),
                    shown.activatedAt?.let { "Activated on" to dayAndTime(it) },
                    "Device" to "${Build.MANUFACTURER} ${Build.MODEL}"
                )
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                shape = AppButtonShape,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                onClick = { clipboard.setText(AnnotatedString(ActivationCode.display(shown.code))) }
            ) { Text("Copy activation code") }
        }
    }
}

private fun dayAndTime(millis: Long): String = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(millis))
