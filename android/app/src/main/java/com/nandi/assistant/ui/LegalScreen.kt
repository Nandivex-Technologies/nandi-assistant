package com.nandi.assistant.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.ui.components.ListGroup
import com.nandi.assistant.ui.components.ListRow
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.theme.NandiTextMuted
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary

const val SUPPORT_EMAIL = "support@nandivex.com"
private const val UPDATED = "Last updated: 1 December 2026"

private class LegalDoc(val title: String, val intro: String, val sections: List<Pair<String, String>>)

private val PRIVACY = LegalDoc(
    "Privacy Policy",
    "${BrandConfig.COMPANY_NAME} built ${BrandConfig.ASSISTANT_NAME} to keep your documents with you. This page explains what stays on your phone and what is shared.",
    listOf(
        "1. What stays on your phone" to "Your documents and your Gemini API key stay on this phone. The key is stored encrypted and is never sent to ${BrandConfig.COMPANY_NAME}.",
        "2. What is sent to Google" to "When you add a document, its text is sent to Google Gemini once so it can be prepared for search. During a conversation, your voice and the passages found for each question are sent to Gemini to produce the reply. This happens under your own key and Google's own terms.",
        "3. What we keep" to "To activate the app we keep your activation code, the phone it is used on and the plan dates. We do not receive your documents, your questions or your voice.",
        "4. Payments" to "Payments are handled by Razorpay. We do not see or store your card or bank details.",
        "5. Crash reports" to "Off unless you turn them on in Settings. They contain stack traces and simple counts only, never questions, documents or the key.",
        "6. Your choices" to "You can remove your key, delete your documents or uninstall the app at any time. To ask about your activation data, write to $SUPPORT_EMAIL."
    )
)

private val TERMS = LegalDoc(
    "Terms & Conditions",
    "By using ${BrandConfig.ASSISTANT_NAME} you agree to these terms.",
    listOf(
        "1. Using the app" to "${BrandConfig.ASSISTANT_NAME} is a voice assistant that answers from the documents you add. You need an activation code to use it, and each code is for the phone it is activated on.",
        "2. Your documents and key" to "You are responsible for the documents you add and for the Gemini API key you use, including any Google charges or limits on that key. Only add documents you have the right to use.",
        "3. Answers" to "Answers come from your documents and an AI model, and can be incomplete or wrong. Check anything important before you rely on it.",
        "4. Plans and codes" to "A plan runs for the period shown on your code. A code can be revoked if it is misused or shared. Do not resell or share codes.",
        "5. No refunds" to "Once an activation code is issued, it is not refundable. Please be sure before you buy.",
        "6. Support" to "For help with your code or the app, write to $SUPPORT_EMAIL.",
        "7. Changes" to "We may update the app and these terms. Continuing to use the app after an update means you accept the new terms."
    )
)

private val DOCS = listOf(PRIVACY, TERMS)

/** A short list of legal pages; each one opens as a plain, readable document. */
@Composable
fun LegalScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableIntStateOf(-1) }
    BackHandler(enabled = open >= 0) { open = -1 }

    PageColumn(modifier) {
        Spacer(Modifier.height(8.dp))
        if (open < 0) {
            ListGroup {
                DOCS.forEachIndexed { i, doc -> ListRow(doc.title, onClick = { open = i }) }
                ListRow(
                    "Contact support", value = SUPPORT_EMAIL, showDivider = false,
                    onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL"))) }
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "© 2026 ${BrandConfig.COMPANY_NAME}. All rights reserved.",
                fontSize = 12.sp, color = NandiTextMuted, modifier = Modifier.fillMaxWidth()
            )
        } else {
            val doc = DOCS[open]
            Text(doc.title, color = NandiTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(UPDATED, color = NandiTextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            Text(doc.intro, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 22.sp)
            doc.sections.forEach { (heading, body) ->
                Spacer(Modifier.height(20.dp))
                Text(heading, color = NandiTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(body, color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
