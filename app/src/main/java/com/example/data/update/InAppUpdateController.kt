package com.example.data.update

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 화면 맨 위 «새 버전» 띠가 보여 줄 것. */
sealed interface UpdateBandState {
    data object Hidden : UpdateBandState
    data object Available : UpdateBandState
    /** [percent]가 null이면 받을 크기를 아직 모른다. */
    data class Downloading(val percent: Int?) : UpdateBandState
    data object Downloaded : UpdateBandState
}

/** «나중에» · 동의 창 거절을 기억하는 곳. 기본은 앱 프로세스 하나에 하나(Activity · ViewModel이 다시 만들어져도 남는다). */
class UpdatePromptMemory {
    @Volatile var done: Boolean = false

    companion object {
        val process = UpdatePromptMemory()
    }
}

/**
 * Play 인앱 업데이트 «유연한» 흐름(앱 사용을 막지 않음). 앱을 열 때 · 앞으로 돌아올 때 [check]를 부른다.
 *
 * - Play가 없는 기기 · 네트워크 없음 · Play에서 받지 않은 설치본(디버그 · 에뮬레이터)은 확인이 실패한다 — 조용히 [UpdateBandState.Hidden].
 *   관리자를 만드는 호출([managerFactory])도 실패 처리 안에 있다.
 * - «나중에» 또는 Play 동의 창 거절 뒤에는 앱 프로세스가 사는 동안([UpdatePromptMemory.process]) 다시 묻지 않는다 — 회전 · 다크 전환 ·
 *   API 30 이하에서 뒤로로 Activity를 닫았다 다시 열어도 같다. 프로세스가 새로 뜨면 다시 확인한다.
 * - 받은 뒤 다시 시작은 사용자가 띠의 단추로만 한다(Play는 유연한 흐름에서 스스로 다시 시작하지 않는다).
 */
class InAppUpdateController(
    managerFactory: () -> AppUpdateManager,
    private val memory: UpdatePromptMemory = UpdatePromptMemory.process
) {
    private val manager: AppUpdateManager? = runCatching(managerFactory).getOrNull()

    private val _state = MutableStateFlow<UpdateBandState>(UpdateBandState.Hidden)
    val state: StateFlow<UpdateBandState> = _state.asStateFlow()

    private var pendingInfo: AppUpdateInfo? = null
    private var listening = false
    /** 동의(RESULT_OK)를 받은 시각. Play가 PENDING · DOWNLOADING을 보내기 전 이 시각부터 [ACCEPT_GRACE_MS] 동안은 진행 띠를 내리지 않는다. */
    private var acceptedAt: Long? = null
    private var disposed = false
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    private val listener = InstallStateUpdatedListener { s ->
        onInstallStatus(s.installStatus(), s.bytesDownloaded(), s.totalBytesToDownload())
    }

    fun check() {
        if (disposed) return
        val m = manager ?: return
        runCatching {
            m.appUpdateInfo
                .addOnSuccessListener { info -> runCatching { onInfo(info) } }
                .addOnFailureListener { /* 확인 실패는 조용히 지나간다(앱 동작 영향 0) */ }
        }
    }

    fun later() {
        memory.done = true
        pendingInfo = null
        if (_state.value == UpdateBandState.Available) _state.value = UpdateBandState.Hidden
    }

    /** «받기». Play 동의 창이 뜨고, 그 결과는 [onFlowResult]로 돌아온다. */
    fun startDownload(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val m = manager ?: return
        val info = pendingInfo ?: return
        pendingInfo = null // AppUpdateInfo 하나로는 흐름을 한 번만 시작할 수 있다(공식 문서)
        memory.done = true
        listen(m)
        val started = runCatching {
            m.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build())
        }.getOrDefault(false)
        // 동의 창이 떠 있는 동안 띠는 내린다. 받기가 시작되면 리스너가 다시 띄운다.
        if (_state.value == UpdateBandState.Available) _state.value = UpdateBandState.Hidden
        if (!started) _state.value = UpdateBandState.Hidden
    }

    /** Play 동의 창의 결과. 수락이면 진행 띠를 먼저 띄우고, 거절 · 실패면 이번 실행에서는 다시 묻지 않는다. */
    fun onFlowResult(resultCode: Int) {
        val m = manager ?: return
        if (resultCode == Activity.RESULT_OK) {
            memory.done = true // 동의 창 사이 프로세스가 새로 떠 기억이 비었어도 이번 실행에서 다시 묻지 않는다
            listen(m) // 동의 창이 떠 있는 동안 프로세스가 새로 떴어도 진행을 받는다
            if (_state.value == UpdateBandState.Hidden) _state.value = UpdateBandState.Downloading(null)
            acceptedAt = SystemClock.uptimeMillis()
            // Play 소식이 끝내 없으면 유예가 지난 뒤 한 번 더 확인해 «받는 중(크기 모름)» 띠를 내린다(앱을 떠나지 않아도).
            runCatching { handler.postDelayed({ check() }, ACCEPT_GRACE_MS + 100) }
        } else {
            memory.done = true
            if (_state.value !is UpdateBandState.Downloaded) _state.value = UpdateBandState.Hidden
        }
    }

    /** «다시 시작». Play가 설치 화면을 띄우고 앱을 새 버전으로 다시 연다. */
    fun restart() {
        val m = manager ?: return
        runCatching { m.completeUpdate().addOnFailureListener { /* 조용히 — 띠는 남아 다시 누를 수 있다 */ } }
    }

    fun dispose() {
        disposed = true
        // 동의 뒤 예약해 둔 확인을 지운다 — 지워진 컨트롤러가 리스너를 다시 붙여 프로세스 끝까지 남기지 않게.
        runCatching { handler.removeCallbacksAndMessages(null) }
        val m = manager ?: return
        if (listening) runCatching { m.unregisterListener(listener) }
        listening = false
    }

    private fun listen(m: AppUpdateManager) {
        if (listening) return
        listening = runCatching { m.registerListener(listener) }.isSuccess
    }

    private fun onInfo(info: AppUpdateInfo) {
        val m = manager ?: return
        when (info.installStatus()) {
            InstallStatus.DOWNLOADED, InstallStatus.DOWNLOADING, InstallStatus.PENDING -> {
                listen(m)
                onInstallStatus(info.installStatus(), info.bytesDownloaded(), info.totalBytesToDownload())
            }
            else -> {
                val available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                    info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                if (available && !memory.done) {
                    pendingInfo = info
                    if (_state.value == UpdateBandState.Hidden) _state.value = UpdateBandState.Available
                } else if (!available && _state.value == UpdateBandState.Available) {
                    pendingInfo = null
                    _state.value = UpdateBandState.Hidden
                }
                // Play가 받는 중 · 다 받음이 아니라고 하면 남은 진행 · 다시 시작 띠를 내린다 — 동의 뒤 Play가 상태를 보내지 않았거나,
                // 화면 밖에 있는 동안 받기가 실패 · 취소돼 리스너를 놓친 경우에도 다음 onResume에서 띠가 닫을 길 없이 남지 않는다.
                // 단 동의 직후(유예 안)에는 Play가 아직 PENDING을 보내기 전일 수 있어 진행 띠를 남긴다(깜빡임 · 진행 안 보임 방지).
                val inGrace = acceptedAt?.let { SystemClock.uptimeMillis() - it < ACCEPT_GRACE_MS } == true
                if (!inGrace && (_state.value is UpdateBandState.Downloading || _state.value == UpdateBandState.Downloaded)) {
                    _state.value = UpdateBandState.Hidden
                }
            }
        }
    }

    private fun onInstallStatus(status: Int, bytes: Long, total: Long) {
        acceptedAt = null // Play 소식이 왔다 — 이제부터는 Play 상태를 그대로 따른다
        _state.value = when (status) {
            InstallStatus.PENDING, InstallStatus.DOWNLOADING -> UpdateBandState.Downloading(percentOf(bytes, total))
            InstallStatus.DOWNLOADED -> UpdateBandState.Downloaded
            InstallStatus.FAILED, InstallStatus.CANCELED, InstallStatus.INSTALLING, InstallStatus.INSTALLED ->
                UpdateBandState.Hidden
            else -> return
        }
    }

    internal companion object {
        const val ACCEPT_GRACE_MS = 30_000L

        fun percentOf(bytes: Long, total: Long): Int? =
            if (total <= 0L) null else ((bytes.coerceAtLeast(0L) * 100L) / total).toInt().coerceIn(0, 100)
    }
}
