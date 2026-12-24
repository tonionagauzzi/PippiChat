package com.vitantonio.nagauzzi.pippichat.view.composable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.view.theme.PippiChatTheme
import com.vitantonio.nagauzzi.pippichat.viewmodel.SettingsUiState
import com.vitantonio.nagauzzi.pippichat.viewmodel.SettingsViewModel

@Composable
internal fun SettingsScreen(viewModel: SettingsViewModel, onResetHistory: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        onDraftChange = viewModel::onDraftChange,
        onSave = viewModel::save,
        onResetHistory = onResetHistory,
        onBack = onBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    state: SettingsUiState,
    onDraftChange: (String) -> Unit,
    onSave: () -> Unit,
    onResetHistory: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmsReset by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.settings_back))
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = state.draft,
                onValueChange = onDraftChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp),
                enabled = state.isLoaded,
                label = { Text(stringResource(R.string.settings_prompt_label)) }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.showsSaved) {
                    Text(stringResource(R.string.settings_saved), style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onSave, enabled = state.canSave) {
                    Text(stringResource(R.string.settings_save))
                }
            }
            HorizontalDivider()
            OutlinedButton(onClick = { confirmsReset = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_reset_history))
            }
        }
    }
    if (confirmsReset) {
        AlertDialog(
            onDismissRequest = { confirmsReset = false },
            title = { Text(stringResource(R.string.settings_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_reset_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmsReset = false
                        onResetHistory()
                    }
                ) {
                    Text(stringResource(R.string.settings_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmsReset = false }) {
                    Text(stringResource(R.string.settings_reset_cancel))
                }
            }
        )
    }
}

@Preview
@Composable
private fun SettingsPreview() {
    PippiChatTheme {
        SettingsContent(
            state = SettingsUiState(draft = DEFAULT_SYSTEM_PROMPT, savedPrompt = DEFAULT_SYSTEM_PROMPT, showsSaved = true),
            onDraftChange = {},
            onSave = {},
            onResetHistory = {},
            onBack = {}
        )
    }
}
