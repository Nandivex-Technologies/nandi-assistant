package com.nandi.assistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.ui.components.ListDivider
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListRow
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHeading
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary

/** Questions people ask, with answers that match what the app does today. */
private val QUESTIONS = listOf(
    "My activation code does not work" to
        "Type the whole code from your email, including NANDI, and check your internet. One code works on one phone. If you " +
        "reinstalled the app, cleared its data or changed phones, report it with the form below and we will help.",
    "How do I renew my plan?" to
        "Buy again on ${BrandConfig.COMPANY_SITE}/products/nandi and choose to renew with your current code. It does not renew " +
        "by itself. Your code and the time left are on the Profile page.",
    "Nandi does not answer from my documents" to
        "Open Knowledge and check that the file was added and prepared. A file that failed can be tried again. Nandi answers " +
        "from your files and says so when they do not cover a question.",
    "A file will not upload" to
        "PDF, Word (.docx), text and Markdown files up to 10 MB are accepted, and PDFs up to 1,000 pages. Password-protected " +
        "PDFs and the old .doc format are not. Split a very long PDF into smaller files.",
    "Nandi cannot hear me" to
        "Allow the microphone for Nandi in your phone's app settings, check that your mic is not muted, and try a higher " +
        "microphone sensitivity in Settings.",
    "My Gemini key shows an error" to
        "Open Settings and test your key. Google sets the limits and any charges on your key, so also check it in Google AI " +
        "Studio. You can remove it and save a new one.",
    "The conversation stopped" to
        "One conversation lasts up to 15 minutes. Tap the mic to start another. It also goes quiet during a phone call.",
    "I paid but did not get a code" to
        "Check your spam folder first. If money was taken and no code arrived, or you were charged twice, send the form below " +
        "with the payment reference. Issued activation codes are not refundable.",
    "How do I update the app?" to
        "Open About. When a newer version is there, you can download it inside the app, and Android asks you before installing."
)

/** Common questions first, then the bug report form: the one way to reach the team from inside the app. */
@Composable
fun HelpScreen(voice: VoiceViewModel, modifier: Modifier = Modifier) {
    var reporting by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var showKeyHelp by remember { mutableStateOf(false) }

    if (showKeyHelp) KeyHelpDialog(onClose = { showKeyHelp = false })
    if (reporting) BugReportDialog(voice, onClose = { reporting = false })

    PageColumn(modifier) {
        SettingsHeading("Common questions")
        ListGroup {
            QUESTIONS.forEachIndexed { i, (question, answer) ->
                if (i > 0) ListDivider()
                Question(question, answer, expanded = open == i) { open = if (open == i) -1 else i }
            }
        }

        SettingsHeading("Guides")
        ListGroup {
            ListRow("How to get a free Gemini key", showDivider = false, onClick = { showKeyHelp = true })
        }

        SettingsHeading("Report a bug")
        PageCard {
            Text(
                "Something not working? Fill in a short form and it reaches our team. We reply to your email.",
                color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp
            )
            Spacer(Modifier.height(14.dp))
            SetupButton("Report a bug", onClick = { reporting = true })
        }
    }
}

/** One question that opens to show its answer. */
@Composable
private fun Question(question: String, answer: String, expanded: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                question, color = NandiTextPrimary, fontSize = 15.sp,
                fontWeight = if (expanded) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f)
            )
            Icon(
                NandiIcons.ChevronRight, contentDescription = if (expanded) "Hide answer" else "Show answer",
                tint = NandiTextMuted, modifier = Modifier.size(20.dp).rotate(if (expanded) 90f else 0f)
            )
        }
        AnimatedVisibility(expanded) {
            Text(answer, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 14.dp))
        }
    }
}
