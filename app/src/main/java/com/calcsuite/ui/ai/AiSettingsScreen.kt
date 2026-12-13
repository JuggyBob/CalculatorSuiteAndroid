package com.calcsuite.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.ai.AiClient
import com.calcsuite.ai.CredentialSaveResult
import com.calcsuite.ai.AiProvider
import com.calcsuite.ai.AiSettings
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.AiUiText
import com.calcsuite.ui.i18n.localizedAiRuntimeMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where the AI feature is set up.
 *
 * The provider, the model and the key are all the user's own, and the key is
 * kept by the phone's keystore rather than in the app's settings.
 */
@Composable
fun AiSettingsScreen(
    settings: AiSettings,
    onSetProvider: (AiProvider) -> Unit,
    onSetModel: (String) -> Unit,
    onSetApiKey: suspend (String) -> CredentialSaveResult,
    onClearApiKey: () -> Unit,
    onTestConnection: suspend (AiProvider, String, String) -> String?,
    onBack: () -> Unit,
) {
    // The test belongs to this destination. Leaving the screen cancels the
    // request, so it cannot keep costing money after the UI is gone.
    val screenScope = rememberCoroutineScope()
    var model by rememberSaveable(settings.model) { mutableStateOf(settings.model) }
    // The key is a secret: never put it in the saved state (which survives
    // process death and can be written to disk). It is cleared after saving or
    // removing it, so a rotation loses nothing the user still needs.
    var apiKey by remember { mutableStateOf("") }
    var keyShown by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testError by remember { mutableStateOf<String?>(null) }
    var keyError by remember { mutableStateOf<String?>(null) }

    val provider = settings.provider

    ToolScaffold(
        title = stringResource(R.string.ai_settings_title),
        subtitle = stringResource(R.string.ai_settings_subtitle),
        onBack = onBack,
    ) {
        SectionCard(title = stringResource(R.string.ai_provider_title)) {
            // There are ten providers, so they are picked from the app's own
            // searchable list rather than from a row of buttons.
            SelectField(
                label = stringResource(R.string.ai_provider_label),
                options = AiProvider.entries.map { Option(it.id, it.label) },
                selected = provider.id,
                onSelect = { id ->
                    AiProvider.byId(id)?.let(onSetProvider)
                    testResult = null
                    testError = null
                },
                searchPlaceholder = stringResource(R.string.ai_provider_search),
            )
            Text(
                AiUiText.visionNote(provider),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        SectionCard(title = stringResource(R.string.ai_model_title)) {
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(stringResource(R.string.ai_model_name_label)) },
                placeholder = {
                    Text(
                        stringResource(
                            R.string.ai_model_name_placeholder,
                            stringResource(R.string.ai_model_example_gpt4o),
                        ),
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.ai_model_name_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            OutlinedButton(
                onClick = { onSetModel(model) },
                enabled = model.isNotBlank() && model != settings.model,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(stringResource(R.string.ai_save_model))
            }
        }

        SectionCard(title = stringResource(R.string.ai_key_title)) {
            val keySaveFailed = stringResource(R.string.ai_key_save_failed)
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(stringResource(R.string.ai_api_key_label)) },
                singleLine = true,
                visualTransformation = if (keyShown) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { keyShown = !keyShown }) {
                        Icon(
                            if (keyShown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(
                                if (keyShown) R.string.ai_hide_key_cd else R.string.ai_show_key_cd,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (settings.hasKey) {
                    stringResource(R.string.ai_key_saved, provider.label)
                } else {
                    stringResource(R.string.ai_key_not_saved)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        screenScope.launch {
                            when (onSetApiKey(apiKey)) {
                                is CredentialSaveResult.Saved -> {
                                    // Only clear the input when the key is
                                    // really stored; on failure the user keeps
                                    // what they typed and can retry.
                                    apiKey = ""
                                    keyError = null
                                    testResult = null
                                    testError = null
                                }
                                is CredentialSaveResult.Failed -> keyError = keySaveFailed
                            }
                        }
                    },
                    enabled = apiKey.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.ai_save_key))
                }
                OutlinedButton(
                    onClick = {
                        onClearApiKey()
                        apiKey = ""
                        keyError = null
                        testResult = null
                    },
                    enabled = settings.hasKey,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.ai_remove_key))
                }
            }
            keyError?.let { ErrorNotice(it) }
        }

        SectionCard(title = stringResource(R.string.ai_connection_title)) {
            Text(
                stringResource(R.string.ai_connection_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    testing = true
                    testResult = null
                    testError = null
                    screenScope.launch {
                        try {
                            // 25-F23: the model being tested is the model that
                            // will be saved, so a passing test never leaves a
                            // different (previously saved) model in place.
                            if (model.isNotBlank() && model != settings.model) {
                                onSetModel(model)
                            }
                            val message = withContext(Dispatchers.IO) {
                                onTestConnection(provider, model, apiKey)
                            }
                            testResult = message
                            testError = null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            testResult = null
                            testError = e.message
                        } finally {
                            testing = false
                        }
                    }
                },
                enabled = !testing && model.isNotBlank(),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(
                    stringResource(
                        if (testing) R.string.ai_testing else R.string.ai_test_connection,
                    ),
                )
            }
            testResult?.let {
                ResultRow(
                    label = stringResource(R.string.ai_connection_title),
                    value = localizedAiRuntimeMessage(it),
                )
            }
            testError?.let { ErrorNotice(localizedAiRuntimeMessage(it)) }
        }

        SectionCard(title = stringResource(R.string.ai_about_sends_title)) {
            Text(
                stringResource(R.string.ai_sends_description, provider.label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.ai_sends_model_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            InfoNote(
                stringResource(R.string.ai_vision_requirement, AiUiText.visionNote(provider)),
            )
        }
    }
}
