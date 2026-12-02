package com.example.debugtools

import android.content.Context
import android.content.Intent
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory

/**
 * 릴리스 변형: 언제나 실제 Play 관리자. 가짜 관리자(화면 점검용)는 src/debug에만 있다.
 * main 코드가 같은 이름을 부르므로 두 변형 모두 컴파일된다.
 */
object UpdateManagerSource {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context, launchIntent: Intent?): AppUpdateManager = AppUpdateManagerFactory.create(context)
}
