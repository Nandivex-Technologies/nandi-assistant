package com.nandi.assistant.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.R
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListRow
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextSecondary

/** The app's name and version, updates and what each release brought, who makes it and how to reach them. */
@Composable
fun AboutScreen(voice: VoiceViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    PageColumn(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Image(
                painterResource(R.drawable.nandi_emblem),
                contentDescription = BrandConfig.COMPANY_NAME,
                modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(BrandConfig.ASSISTANT_NAME, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Voice assistant for your own documents",
                fontSize = 14.sp, color = NandiTextSecondary, textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(28.dp))
        UpdateSection(voice)
        Spacer(Modifier.height(20.dp))
        ListGroup {
            if (version.isNotEmpty()) ListRow("Version", value = version)
            ListRow("Developer", value = BrandConfig.COMPANY_NAME)
            ListRow(
                "Website", value = BrandConfig.COMPANY_SITE,
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://${BrandConfig.COMPANY_SITE}"))) }
            )
            ListRow(
                "Support", value = SUPPORT_EMAIL, showDivider = false,
                onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL"))) }
            )
        }
        ReleaseHistory(voice, version)
        Spacer(Modifier.height(20.dp))
        Text(
            "© 2026 ${BrandConfig.COMPANY_NAME}. All rights reserved.",
            fontSize = 12.sp, color = NandiTextMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
    }
}
