package com.nandi.assistant.ui

import android.os.Build
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.brand.BrandConfig
import com.nandi.assistant.license.ActivationCode
import com.nandi.assistant.support.BugReport
import com.nandi.assistant.support.BugReportClient
import com.nandi.assistant.ui.components.NandiTextField
import com.nandi.assistant.ui.components.PageCard
import com.nandi.assistant.ui.components.PageColumn
import com.nandi.assistant.ui.components.SettingsHint
import com.nandi.assistant.ui.components.SquareButton
import com.nandi.assistant.ui.icons.NandiIcons
import com.nandi.assistant.ui.theme.NandiBackground
import com.nandi.assistant.ui.theme.NandiError
import com.nandi.assistant.ui.theme.NandiTextPrimary
import com.nandi.assistant.ui.theme.NandiTextSecondary
import kotlinx.coroutines.launch

/** The bug report form, over the whole screen. It is the one way to reach the team from inside the app. */
@Composable
fun BugReportDialog(voice: VoiceViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by voice.profile.collectAsStateWithLifecycle()
    var title by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    // Starts as the address on the activation code; whatever the person types replaces it.
    var typedEmail by rememberSaveable { mutableStateOf<String?>(null) }
    val email = typedEmail ?: profile?.contactEmail.orEmpty()
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var sent by rememberSaveable { mutableStateOf(false) }

    fun submit() {
        val report = BugReport(
            title = title,
            details = details,
            email = email,
            name = profile?.name,
            activationCode = profile?.code?.let { ActivationCode.display(it) },
            appVersion = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty(),
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            osVersion = Build.VERSION.RELEASE.orEmpty()
        )
        error = report.problem()
        if (error != null) return
        sending = true
        scope.launch {
            val failure = BugReportClient.send(report, BrandConfig.BUG_REPORT_URL)
            sending = false
            error = failure
            sent = failure == null
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = NandiBackground, contentColor = NandiTextPrimary) {
            PageColumn(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(top = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SquareButton(NandiIcons.ArrowBack, "Back", onClick = onClose)
                    Spacer(Modifier.size(12.dp))
                    Text("Report a bug", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                }

                if (sent) {
                    PageCard {
                        Text("Report sent", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Thank you. If we need more, we will write to $email.", color = NandiTextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(16.dp))
                        SetupButton("Done", onClick = onClose)
                    }
                } else {
                    PageCard {
                        NandiTextField(
                            value = title,
                            onValueChange = { title = it.take(BugReport.MAX_TITLE); error = null },
                            label = "What went wrong?",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                        )
                        Spacer(Modifier.height(12.dp))
                        NandiTextField(
                            value = details,
                            onValueChange = { details = it.take(BugReport.MAX_DETAILS); error = null },
                            label = "Details",
                            placeholder = "What you did, what you expected and what happened",
                            minLines = 5,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                        )
                        Spacer(Modifier.height(12.dp))
                        NandiTextField(
                            value = email,
                            onValueChange = { typedEmail = it.take(120); error = null },
                            label = "Your email",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false)
                        )
                        error?.let {
                            Spacer(Modifier.height(10.dp))
                            Text(it, color = NandiError, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        Spacer(Modifier.height(16.dp))
                        SetupButton("Send report", busy = sending, onClick = ::submit)
                    }
                    Spacer(Modifier.height(10.dp))
                    SettingsHint(
                        "Sent with it: your name and activation code if the phone is activated, the app version, phone model and Android version.",
                        Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}
