package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.example.data.update.UpdateBandState

internal object UpdateBandText {
    const val AVAILABLE_TITLE = "새 버전"
    const val AVAILABLE_BODY = "앱을 쓰는 동안 새 버전을 받아 둘 수 있습니다."
    const val LATER = "나중에"
    const val DOWNLOAD = "받기"
    const val DOWNLOADING_TITLE = "새 버전 받는 중"
    const val DOWNLOADING_BODY = "받는 동안에도 앱을 그대로 쓸 수 있습니다."
    const val DOWNLOADED_TITLE = "새 버전 준비 끝"
    const val DOWNLOADED_BODY = "다시 시작하면 새 버전으로 바뀌며 기록은 그대로 남습니다."
    const val RESTART = "다시 시작"

    fun downloadingBody(percent: Int?): String = if (percent == null) DOWNLOADING_BODY else "$percent% · $DOWNLOADING_BODY"
}

/**
 * 화면 맨 위에 붙는 «새 버전» 띠. 겹쳐 그리지 않고 아래 화면을 밀어 내리므로 목록 맨 아래 항목 · 촬영 단추 · 스낵바를 가리지 않는다.
 * 상태 표시줄 높이는 이 띠가 먹는다(호출하는 쪽이 아래 화면에서 그만큼 소비한다).
 * TalkBack은 제목(상태가 바뀔 때만 바뀐다)만 알린다 — 진행률 숫자는 알리지 않는다.
 */
@Composable
fun UpdateBand(
    state: UpdateBandState,
    onLater: () -> Unit,
    onDownload: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state == UpdateBandState.Hidden) return
    val title = when (state) {
        UpdateBandState.Available -> UpdateBandText.AVAILABLE_TITLE
        is UpdateBandState.Downloading -> UpdateBandText.DOWNLOADING_TITLE
        else -> UpdateBandText.DOWNLOADED_TITLE
    }
    val body = when (state) {
        UpdateBandState.Available -> UpdateBandText.AVAILABLE_BODY
        is UpdateBandState.Downloading -> UpdateBandText.downloadingBody(state.percent)
        else -> UpdateBandText.DOWNLOADED_BODY
    }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth().testTag("update_band")
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Text(
                        text = body,
                        // 한국어 줄바꿈을 음절이 아니라 어절에서(«있습/니다» 방지 · API 33+에서 적용, 그 아래는 기본 줄바꿈).
                        style = MaterialTheme.typography.bodySmall.copy(
                            lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    when (state) {
                        UpdateBandState.Available -> {
                            TextButton(onClick = onLater, modifier = Modifier.testTag("update_later")) { Text(UpdateBandText.LATER) }
                            TextButton(onClick = onDownload, modifier = Modifier.testTag("update_download")) {
                                Text(UpdateBandText.DOWNLOAD, fontWeight = FontWeight.Bold)
                            }
                        }
                        UpdateBandState.Downloaded -> {
                            TextButton(onClick = onRestart, modifier = Modifier.testTag("update_restart")) {
                                Text(UpdateBandText.RESTART, fontWeight = FontWeight.Bold)
                            }
                        }
                        else -> Spacer(Modifier.width(8.dp))
                    }
                }
            }
            if (state is UpdateBandState.Downloading) {
                Spacer(Modifier.height(6.dp))
                val bar = Modifier.fillMaxWidth().padding(end = 8.dp).testTag("update_progress")
                if (state.percent == null) LinearProgressIndicator(modifier = bar)
                else LinearProgressIndicator(progress = { state.percent / 100f }, modifier = bar)
            }
        }
    }
}
