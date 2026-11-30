package com.nandi.assistant.ui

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.R
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextSecondary

/** Who makes the app, what it does with a person's documents and where their data goes. */
@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    PageColumn(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Image(
                painterResource(R.drawable.nirman_emblem),
                contentDescription = BrandConfig.COMPANY_NAME,
                modifier = Modifier.size(96.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(BrandConfig.ASSISTANT_NAME, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text("Voice assistant for your own documents", fontSize = 14.sp, color = NandiTextSecondary)
            if (version.isNotEmpty()) Text("Version $version", fontSize = 12.sp, color = NandiTextMuted)
        }

        SettingsHeading("What it does")
        PageCard {
            Text(
                "${BrandConfig.ASSISTANT_NAME} answers spoken questions using only the documents you add. " +
                    "If the answer is not in them, it says so instead of guessing.",
                color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp
            )
        }

        SettingsHeading("Your data")
        PageCard {
            Text(
                "Documents and the Gemini key stay on this phone. The key is stored encrypted.\n\n" +
                    "When you add a document, its text is sent to Google Gemini once so it can be prepared for search. " +
                    "During a conversation, your voice and the passages found for each question are sent to Gemini to " +
                    "produce the reply.\n\n" +
                    "Crash reports are off unless you turn them on in Settings.",
                color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp
            )
        }

        SettingsHeading("Made by")
        PageCard {
            Text(BrandConfig.COMPANY_NAME, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(BrandConfig.COMPANY_SITE, fontSize = 14.sp, color = NandiTextSecondary)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "© 2026 ${BrandConfig.COMPANY_NAME}. All rights reserved.",
            fontSize = 12.sp, color = NandiTextMuted, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
    }
}
