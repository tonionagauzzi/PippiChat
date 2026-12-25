package com.vitantonio.nagauzzi.pippichat.ui.view.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.AiAssistantBubble
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.BubbleText
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.DateSeparatorBackground
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.ResendTint
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.TimeText
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.UserBubble

private val BubbleMaxWidth = 240.dp
private val AiAssistantBubbleShape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp)
private val UserBubbleShape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomEnd = 18.dp, bottomStart = 18.dp)

@Composable
internal fun AiAssistantMessageRow(text: String, time: String?, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Image(
            painter = painterResource(R.drawable.pippi_face),
            contentDescription = stringResource(R.string.pippi_name),
            modifier = Modifier.size(40.dp).clip(CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            BubbleText(text = text, color = AiAssistantBubble, shape = AiAssistantBubbleShape, onClick = onClick)
            if (time != null) {
                Spacer(Modifier.width(4.dp))
                TimeLabel(time)
            }
        }
    }
}

@Composable
internal fun UserMessageRow(text: String, time: String, failed: Boolean, onResend: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom
    ) {
        if (failed) {
            IconButton(onClick = onResend, modifier = Modifier.size(32.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_resend),
                    contentDescription = stringResource(R.string.resend),
                    tint = ResendTint
                )
            }
        }
        TimeLabel(time)
        Spacer(Modifier.width(4.dp))
        BubbleText(text = text, color = UserBubble, shape = UserBubbleShape)
    }
}

@Composable
internal fun DateSeparatorLabel(label: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        RoundLabel(
            text = label,
            background = DateSeparatorBackground,
            fontSize = 12.sp,
            padding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun RoundLabel(text: String, background: Color, fontSize: TextUnit, padding: PaddingValues) {
    Text(
        text = text,
        color = Color.White,
        fontSize = fontSize,
        modifier = Modifier
            .background(background, CircleShape)
            .padding(padding)
    )
}

@Composable
private fun BubbleText(text: String, color: Color, shape: RoundedCornerShape, onClick: (() -> Unit)? = null) {
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClickLabel = stringResource(R.string.speak_again), onClick = onClick)
    } else {
        Modifier
    }
    Text(
        text = text,
        color = BubbleText,
        fontSize = 16.sp,
        modifier = Modifier
            .widthIn(max = BubbleMaxWidth)
            .clip(shape)
            .background(color)
            .then(clickModifier)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun TimeLabel(time: String) {
    Text(text = time, color = TimeText, fontSize = 10.sp)
}
