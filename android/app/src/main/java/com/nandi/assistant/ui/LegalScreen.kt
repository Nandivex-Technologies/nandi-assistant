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
private const val UPDATED = "Last updated: 4 December 2026"

private class LegalDoc(val title: String, val intro: String, val sections: List<Pair<String, String>>)

private val PRIVACY = LegalDoc(
    "Privacy Policy",
    "How ${BrandConfig.COMPANY_NAME} handles information in the ${BrandConfig.ASSISTANT_NAME} app: what stays on your phone, what is sent to Google and what we keep.",
    listOf(
        "1. What stays on your phone" to "Your documents, their search data, your pictures and your Gemini API key are stored on this phone. The key is stored encrypted. It goes only to Google, with the requests the app makes, and is never sent to ${BrandConfig.COMPANY_NAME}. A copy of your activation details is kept on the phone for the Profile page. The app does not save your conversations to the phone.",
        "2. What is sent to Google when you add content" to "Using your key, the app sends Google Gemini what it needs to work. When you add a document, this is the whole PDF, or the text of a Word, text or Markdown file, followed by its sections to prepare search, and its title, section titles and a short excerpt to write a short description. For a picture, its title and description are sent; the picture itself stays on your phone. Editing sends the changed text again, and changing a document's title can send all its sections again.",
        "3. What is sent to Google during a conversation" to "Your voice, the search questions, the passages found with their document titles, section names and page numbers, and the titles of your documents and pictures with the documents' short descriptions. While the app stays open, the text of your recent conversation can be sent again when a new connection starts. The date and time on your phone are sent when a reply needs them. Testing your key and listing extra voices also contact Google. Google handles all of this under its own terms for your key.",
        "4. What we keep" to "When you buy or start a free trial we keep the name, email and phone number you enter, your activation code, the payment or trial record and the plan dates. Your name, email, phone number and plan details are stored with the code in our licence database on Google Firebase. When the app is activated, that database also stores an anonymous id for the phone, the phone model and the times of activation and last use. We do not receive your documents, your questions or your voice.",
        "5. Payments" to "Payments are handled by Razorpay. We do not see or store your card or bank details. We keep the payment reference and amount so we can match a payment to a code.",
        "6. Crash reports and usage counts" to "Off unless you turn on Send crash reports in Settings. When on, the app sends crash reports and a few usage counts (a document was added, a document was deleted, a conversation was started) to Google Firebase. Firebase also records standard technical details of its own, such as the phone model, Android version, app use and an identifier for the installation. Your questions, documents and key are not included.",
        "7. App updates" to "The app checks updates.nandivex.com for a new version and downloads updates from there. Like any web request, this shows the server your IP address.",
        "8. Sharing and retention" to "We share information only with providers that help us run our business (for example email, payments and Google Firebase), or when the law requires it. We keep activation and purchase details only as long as needed for the purposes above.",
        "9. Your choices" to "You can remove your key, delete your documents and pictures or uninstall the app at any time. Uninstalling removes what is stored on the phone, not the activation and purchase details we keep. To access, correct or delete those, write to $SUPPORT_EMAIL."
    )
)

private val TERMS = LegalDoc(
    "Terms & Conditions",
    "By using ${BrandConfig.ASSISTANT_NAME} you agree to these terms.",
    listOf(
        "1. Using the app" to "${BrandConfig.ASSISTANT_NAME} is a voice assistant that answers from the documents you add. You need an activation code to use it, and each code is for the phone it is activated on. It also needs Android 8 or newer on a 64-bit Arm phone, an internet connection and your own Google Gemini API key. If you reinstall the app or change phones, write to us.",
        "2. Your documents and key" to "You are responsible for the documents you add and for the Gemini API key you use, including any Google charges or limits on that key. Only add documents you have the right to use.",
        "3. Answers" to "Answers come from your documents and an AI model, and can be incomplete or wrong. Check anything important before you rely on it.",
        "4. Plans and codes" to "A plan runs for the period shown on your code. A code can be revoked if it is misused or shared. Do not resell or share codes.",
        "5. No refunds" to "Once an activation code is issued, it is not refundable. Please be sure before you buy. If money was taken but you did not receive a code, or you were charged twice for the same purchase, write to us with the payment reference and we will fix it or return the extra amount to the original payment method.",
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
