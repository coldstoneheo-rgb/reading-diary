package com.example

import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

/**
 * 시험마다 만든 ViewModel을 시험이 끝날 때 비운다(공용 · 2026-11-29 3번째 빌드 뒤).
 *
 * 왜: 시험 안에서 `ReadingViewModel(...)`을 직접 만들면 ViewModelStore에 들지 않아 `onCleared`가 불리지 않는다.
 * 그 viewModelScope의 Room Flow 수집은 다음 시험까지 살아 있다가, 뒤 시험이 DB를 닫거나(`connection pool has been closed`)
 * 표 이름을 잠시 바꾸면(`no such table`) 터지고, kotlinx-coroutines-test가 그 예외를 **뒤 시험**의
 * `UncaughtExceptionsBeforeTest`로 보고했다(DiaryFormSubmitScreenTest · FirstRunSafetyTest에서 관찰, 단독 실행은 통과).
 * 그래서 VM을 만드는 시험 전부가 이 규칙을 거친다 — 한 곳이라도 빠지면 그 VM이 다른 시험을 깨뜨릴 수 있다
 * (`ViewModelCleanupPolicyTest`가 고정한다).
 *
 * 쓰는 법: `@get:Rule(order = ViewModelCleanupRule.ORDER) val viewModels = ViewModelCleanupRule()`, 만들 때 `viewModels.keep(…)`.
 * [ORDER]는 기본 순서(-1)보다 바깥이라, compose 시험 규칙이 화면을 먼저 내린 뒤 VM을 비운다(화면이 비워진 VM을 읽지 않게).
 * 규칙의 정리는 `@After`보다 **늦게** 돈다 — `@After`에서 DB를 닫는 시험은 닫기 전에 [clear]를 먼저 부른다.
 */
class ViewModelCleanupRule : ExternalResource() {

  private val store = ViewModelStore()
  private var count = 0

  /** [vm]을 이 시험의 저장소에 담아 돌려준다. 시험이 끝나면 `onCleared` → viewModelScope 취소. */
  fun <T : ViewModel> keep(vm: T): T {
    val factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <V : ViewModel> create(modelClass: Class<V>): V = vm as V
    }
    return ViewModelProvider(store, factory)["vm${count++}", vm.javaClass]
  }

  /** 시험 중간에 비워야 할 때(예: DB를 닫기 전). 두 번 불러도 된다. */
  fun clear() {
    store.clear()
    // 취소로 깨어난 메인 루퍼 작업을 이 시험 안에서 끝낸다(다음 시험으로 넘기지 않는다).
    shadowOf(Looper.getMainLooper()).idle()
  }

  override fun after() = clear()

  companion object {
    /** JUnit 규칙 순서: 낮을수록 바깥. 기본값 -1인 compose 규칙보다 바깥에 둔다. */
    const val ORDER = -10
  }
}
