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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandi.assistant.license.LicenseState
import com.nandi.assistant.ui.VoiceViewModel

/** Shown instead of the mic while this phone is not registered. */
@Composable
fun ActivationCard(state: LicenseState, viewModel: VoiceViewModel) {
    val activation by viewModel.activation.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxWidth().padding(bottom = 24.dp),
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
            else -> {
                Text(
                    if (state == LicenseState.REVOKED) "This phone has been removed by the owner. Enter a new activation code to use the assistant again."
                    else "Enter the activation code you received from the owner to use this assistant on this phone.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(20) },
                    label = { Text("Activation code") },
                    placeholder = { Text("NANDI-XXXX-XXXX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth()
                )
                activation.message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (activation.running) {
                    CircularProgressIndicator()
                } else {
                    Button(enabled = code.isNotBlank(), onClick = { viewModel.activate(code) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Activate")
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
