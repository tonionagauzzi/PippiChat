package com.vitantonio.nagauzzi.pippichat.ui.view.screen

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import com.vitantonio.nagauzzi.pippichat.ui.view.component.AiAssistantMessageRow
import com.vitantonio.nagauzzi.pippichat.ui.view.component.ChatInputBar
import com.vitantonio.nagauzzi.pippichat.ui.view.component.ChatTopBar
import com.vitantonio.nagauzzi.pippichat.ui.view.component.DateSeparatorLabel
import com.vitantonio.nagauzzi.pippichat.ui.view.component.NewChatConfirmDialog
import com.vitantonio.nagauzzi.pippichat.ui.view.component.RoundLabel
import com.vitantonio.nagauzzi.pippichat.ui.view.component.UserMessageRow
import com.vitantonio.nagauzzi.pippichat.ui.view.model.ChatListItem
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.NoticeBackground
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.PippiChatTheme
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.ChatUiState
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.ChatViewModel
import java.time.LocalDate

@Composable
internal fun ChatScreen(viewModel: ChatViewModel, onSettingsClick: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 許可が済んでいれば、ダイアログを出さずに結果だけが届く
    val microphonePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startListening()
    }
    LifecycleStartEffect(viewModel) {
        onStopOrDispose { viewModel.stopListening() }
    }
    ChatContent(
        state = state,
        onInputChange = viewModel::onInputChange,
        onSend = viewModel::send,
        onCancel = viewModel::cancel,
        onStartListening = { microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        onStopListening = viewModel::stopListening,
        onResend = viewModel::resend,
        onSpeakAgain = viewModel::speakAgain,
        onRetryGreeting = viewModel::retryGreeting,
        onStartNewChat = viewModel::startNewChat,
        onSettingsClick = {
            // 認証の画面が重なっている間は、チャット画面が裏に回った扱いにならないことがある
            viewModel.stopListening()
            onSettingsClick()
        }
    )
}

@Composable
private fun ChatContent(
    state: ChatUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onResend: (Long) -> Unit,
    onSpeakAgain: (Long) -> Unit,
    onRetryGreeting: () -> Unit,
    onStartNewChat: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    var confirmsNewChat by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        // 考え込んで画面に触れない間に画面が消えると、裏に回った扱いになって聞き取りが終わる
        modifier = if (state.isListening) Modifier.keepScreenOn() else Modifier,
        topBar = { ChatTopBar(onNewChatClick = { confirmsNewChat = true }, onSettingsClick = onSettingsClick) },
        bottomBar = {
            ChatInputBar(
                input = state.input,
                inputButton = state.inputButton,
                canSend = state.canSend,
                isWaitingReply = state.isWaitingReply,
                onInputChange = onInputChange,
                onSend = onSend,
                onCancel = onCancel,
                onStartListening = onStartListening,
                onStopListening = onStopListening
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            MessageList(
                items = state.items,
                isWaitingReply = state.isWaitingReply,
                onResend = onResend,
                onSpeakAgain = onSpeakAgain
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.showsNotice) {
                    RoundLabel(
                        text = stringResource(R.string.reply_failed_notice),
                        background = NoticeBackground,
                        fontSize = 13.sp,
                        padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                if (state.showsGreetingRetry) {
                    Button(onClick = onRetryGreeting) {
                        Text(stringResource(R.string.retry_greeting))
                    }
                }
            }
        }
    }
    if (confirmsNewChat) {
        NewChatConfirmDialog(
            onConfirm = {
                confirmsNewChat = false
                onStartNewChat()
            },
            onDismiss = { confirmsNewChat = false }
        )
    }
}

@Composable
private fun MessageList(
    items: List<ChatListItem>,
    isWaitingReply: Boolean,
    onResend: (Long) -> Unit,
    onSpeakAgain: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    // キーつきの一覧は見えていた項目の位置を保つので、そのままだと新しい吹き出しが入力欄の裏に隠れる
    LaunchedEffect(items.lastOrNull()?.key, isWaitingReply) {
        listState.requestScrollToItem(0)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isWaitingReply) {
            item(key = "waiting") {
                AiAssistantMessageRow(text = stringResource(R.string.waiting_reply), time = null, onClick = null)
            }
        }
        items(items.asReversed(), key = { it.key }) { item ->
            when (item) {
                is ChatListItem.DateSeparator -> DateSeparatorLabel(item.label)
                is ChatListItem.Bubble -> when (item.sender) {
                    Sender.AI_ASSISTANT -> AiAssistantMessageRow(
                        text = item.text,
                        time = item.time,
                        onClick = { onSpeakAgain(item.id) }
                    )
                    Sender.USER -> UserMessageRow(
                        text = item.text,
                        time = item.time,
                        failed = item.failed,
                        onResend = { onResend(item.id) }
                    )
                }
            }
        }
    }
}

private val previewItems = listOf(
    ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16)),
    ChatListItem.Bubble(1, Sender.AI_ASSISTANT, "やっほー！ぴっぴだよ。きょうはなにをしてあそんだの？", "18:02", failed = false),
    ChatListItem.Bubble(2, Sender.USER, "こうえんですべりだいした！", "18:03", failed = false)
)

@Composable
private fun ChatContentPreview(state: ChatUiState) {
    PippiChatTheme {
        ChatContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}

@Preview
@Composable
private fun ConversationPreview() {
    ChatContentPreview(ChatUiState(items = previewItems, input = "たのしかった"))
}

@Preview
@Composable
private fun StartListeningPreview() {
    ChatContentPreview(ChatUiState(items = previewItems, isVoiceInputAvailable = true))
}

@Preview
@Composable
private fun ListeningPreview() {
    ChatContentPreview(ChatUiState(items = previewItems, isVoiceInputAvailable = true, isListening = true))
}

@Preview
@Composable
private fun WaitingReplyPreview() {
    ChatContentPreview(ChatUiState(items = previewItems, isWaitingReply = true))
}

@Preview
@Composable
private fun ReplyFailedPreview() {
    val failed = previewItems.dropLast(1) + (previewItems.last() as ChatListItem.Bubble).copy(failed = true)
    ChatContentPreview(ChatUiState(items = failed, showsNotice = true))
}

@Preview
@Composable
private fun GreetingFailedPreview() {
    ChatContentPreview(ChatUiState(showsNotice = true, showsGreetingRetry = true))
}
