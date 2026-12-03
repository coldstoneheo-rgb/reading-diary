package com.example.debugtools

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.tasks.Task
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.model.AppUpdateType

/**
 * 디버그 전용: 실행 인텐트에 `debug_fake_update`가 있으면 Play 대신 가짜 관리자를 물려 «새 버전» 띠를 화면에서 점검한다.
 *
 *     adb shell am start -n <패키지>/com.example.MainActivity --es debug_fake_update available
 *
 * «받기» → (동의 창 대신) 곧바로 수락 → 20MB를 1.5초마다 10%씩 받음 → 다 받음 → «다시 시작» → 1초 뒤 설치 끝(띠가 내려간다).
 * 실제 다시 시작은 일어나지 않는다. 인텐트에 값이 없으면 실제 Play 관리자(디버그 설치본은 Play 것이 아니라 확인이 조용히 실패한다).
 */
object UpdateManagerSource {
    const val EXTRA = "debug_fake_update"

    fun create(context: Context, launchIntent: Intent?): AppUpdateManager =
        if (launchIntent?.getStringExtra(EXTRA) == "available") ScriptedFakeUpdateManager(context)
        else AppUpdateManagerFactory.create(context)
}

private class ScriptedFakeUpdateManager(context: Context) : FakeAppUpdateManager(context) {
    private val handler = Handler(Looper.getMainLooper())

    init { setUpdateAvailable(Int.MAX_VALUE, AppUpdateType.FLEXIBLE) }

    override fun startUpdateFlowForResult(
        appUpdateInfo: AppUpdateInfo,
        activityResultLauncher: ActivityResultLauncher<IntentSenderRequest>,
        options: AppUpdateOptions
    ): Boolean {
        val started = super.startUpdateFlowForResult(appUpdateInfo, activityResultLauncher, options)
        if (!started) return false
        handler.postDelayed({
            userAcceptsUpdate()
            downloadStarts()
            setTotalBytesToDownload(TOTAL)
            step(0)
        }, 800)
        return true
    }

    private fun step(tenth: Int) {
        if (tenth > 10) { downloadCompletes(); return }
        setBytesDownloaded(TOTAL * tenth / 10)
        handler.postDelayed({ step(tenth + 1) }, 1500)
    }

    override fun completeUpdate(): Task<Void> {
        val task = super.completeUpdate()
        handler.postDelayed({ installCompletes() }, 1000)
        return task
    }

    private companion object { const val TOTAL = 20L * 1024 * 1024 }
}
