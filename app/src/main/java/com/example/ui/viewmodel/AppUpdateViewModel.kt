package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.update.InAppUpdateController

/**
 * «새 버전» 띠의 상태를 Activity보다 오래 들고 있는다 — 회전 · 다크 모드 전환으로 Activity가 다시 만들어져도
 * «나중에» · 동의 창 거절이 유지된다(앱 프로세스가 살아 있는 동안).
 */
class AppUpdateViewModel(val controller: InAppUpdateController) : ViewModel() {
    override fun onCleared() {
        controller.dispose()
    }

    companion object {
        /** 이름으로 만드는 반사 생성자 없이 만든다(R8 유지 규칙이 필요 없다). */
        fun factory(createController: () -> InAppUpdateController): ViewModelProvider.Factory = viewModelFactory {
            initializer { AppUpdateViewModel(createController()) }
        }
    }
}
