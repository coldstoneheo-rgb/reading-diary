package com.example.ui.theme

import android.content.res.AssetManager
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * 교보 손글씨 2020 박도연(TASK-2026-1204). 파일은 레포 밖에 있고 빌드가 assets/fonts/로 이름 · 바이트 그대로 복사한다
 * (app/build.gradle.kts «교보 글꼴»). 파일이 없는 빌드(CI · 파일 없는 개발 PC)에서는 null → 부르는 쪽이 기기 글꼴을 쓴다.
 *
 * 굵기는 1개(Normal)뿐이다. Typeface 하나로 묶지 않고 Font(path, assets, weight)로 만들어, 굵게 요청은 Compose가 합성 굵기로 그린다.
 */
/** 손글씨 글꼴. null = 파일 없는 빌드이거나 아직 못 읽음 → 기기 글꼴. 문장을 읽는 자리만 이것을 쓴다(자리는 비교판으로 정함). */
val LocalHandwritingFont = staticCompositionLocalOf<FontFamily?> { null }

object HandwritingFont {
  const val ASSET_DIR = "fonts"

  /** 첫 프레임을 글꼴 읽기에 맞춰 늦추는 상한. 넘으면 기기 글꼴로 먼저 그리고 다 읽으면 바꾼다. */
  const val FIRST_FRAME_WAIT_MS = 400L

  /** assets/fonts/ 목록에서 글꼴 파일 하나를 고른다(이름 순 첫 .otf/.ttf). 없으면 null. 순수 함수 — JVM 시험. */
  fun pickAsset(names: Array<String>?): String? =
    names
      ?.filter { it.endsWith(".otf", ignoreCase = true) || it.endsWith(".ttf", ignoreCase = true) }
      ?.minOrNull()
      ?.let { "$ASSET_DIR/$it" }

  fun family(assets: AssetManager): FontFamily? =
    pickAsset(assets.list(ASSET_DIR))?.let { FontFamily(Font(it, assets, FontWeight.Normal)) }
}
