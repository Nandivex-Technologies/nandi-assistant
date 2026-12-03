package com.nandi.assistant.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.ui.VoiceViewModel

/** Shown instead of the mic while this phone is not registered. */
@Composable
fun ActivationCard(state: LicenseState, viewModel: VoiceViewModel) {
    val activation by viewModel.activation.collectAsStateWithLifecycle()
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val code = field.text

    Column(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (state) {
            LicenseState.CHECKING -> {
                CircularProgressIndicator()
                Text("Checking this phone", style = MaterialTheme.typography.bodyMedium)
            }
            LicenseState.NEEDS_INTERNET -> {
                Text(
                    "This phone could not be checked. Connect to the internet and try again.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
                )
                OutlinedButton(onClick = viewModel::retryLicenseCheck) { Text("Try again") }
            }
            LicenseState.EXPIRED -> {
                Text(
                    "Your Nandi access has ended. Renew it at nandivex.com and tap Try again. Your activation code stays the same.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
                )
                OutlinedButton(onClick = viewModel::retryLicenseCheck) { Text("Try again") }
            }
            else -> {
                Text(
                    "Enter the activation code you received to use Nandi on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = field,
                    onValueChange = {
                        val text = com.nandi.assistant.license.ActivationCode.formatTyping(it.text)
                        // Keep the cursor at the end so fast typing or pasting never lands in the middle.
                        field = androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(text.length))
                    },
                    placeholder = { Text("NANDI-XXXX-XXXX-XXXX", fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, letterSpacing = 1.sp) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, letterSpacing = 1.sp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth()
                )
                activation.message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (activation.running) {
                    CircularProgressIndicator()
                } else {
                    Button(enabled = com.nandi.assistant.license.ActivationCode.normalise(code) != null, onClick = { viewModel.activate(code) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Activate")
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
