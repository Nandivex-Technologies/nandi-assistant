package com.nandi.assistant.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.R
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.ui.components.Chip
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListRow
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.theme.NandiAccent
import com.nandi.assistant.ui.theme.NandiOutline
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextSecondary
import com.nandi.assistant.update.AppVersion
import com.nandi.assistant.update.ReleaseNote
import java.text.SimpleDateFormat
import java.util.Locale

/** Four plain sections: the app and its version, updates, what the latest release brought, and how to reach the maker. */
@Composable
fun AboutScreen(voice: VoiceViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    val history by voice.releaseHistory.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { voice.onAppForegrounded() }

    PageColumn(modifier) {
        PageCard(Modifier.padding(top = 8.dp)) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.nandi_emblem), contentDescription = BrandConfig.COMPANY_NAME, modifier = Modifier.size(84.dp))
                Spacer(Modifier.height(12.dp))
                Text(BrandConfig.ASSISTANT_NAME, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(BrandConfig.DEVELOPED_BY, fontSize = 13.sp, color = NandiTextMuted)
                if (version.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Chip("Version $version")
                }
            }
        }

        SettingsHeading("Updates")
        UpdateSection(voice)

        history.firstOrNull()?.let { latest ->
            SettingsHeading("What's new")
            LatestRelease(latest, remember(version) { AppVersion.codeOf(version) })
        }

        SettingsHeading("Contact")
        ListGroup {
            ListRow(
                "Website", value = BrandConfig.COMPANY_SITE,
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://${BrandConfig.COMPANY_SITE}"))) }
            )
            ListRow(
                "Support", value = SUPPORT_EMAIL, showDivider = false,
                onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL"))) }
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "© 2026 ${BrandConfig.COMPANY_NAME}", fontSize = 12.sp, color = NandiTextMuted,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
        )
    }
}

/** The newest release only: its number and date, a line under them, and what it brought as a short list. */
@Composable
private fun LatestRelease(note: ReleaseNote, installed: Int?) {
    PageCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Version ${note.versionName}", style = MaterialTheme.typography.titleSmall)
                if (note.date.isNotEmpty()) Text(readableDate(note.date), fontSize = 12.sp, color = NandiTextMuted)
            }
            when {
                installed == null -> Unit
                note.versionCode == installed -> Chip("Installed")
                note.versionCode > installed -> Chip("New")
            }
        }
        Box(Modifier.padding(top = 12.dp, bottom = 2.dp).fillMaxWidth().height(1.dp).background(NandiOutline))
        note.notes.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() }.forEach { line ->
            Row(Modifier.padding(top = 10.dp)) {
                Box(Modifier.padding(top = 8.dp).size(5.dp).background(NandiAccent, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(line, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
    }
}

/** "2026-12-03" as "3 Dec 2026"; anything else is shown as it came. */
private fun readableDate(date: String): String = runCatching {
    SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).parse(date)!!)
}.getOrDefault(date)
