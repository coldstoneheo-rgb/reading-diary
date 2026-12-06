package com.example.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * 교보 손글씨 2020 박도연(TASK-2026-1204). 파일은 레포 밖에 있고 빌드가 assets/fonts/로 이름 · 바이트 그대로 복사한다
 * (app/build.gradle.kts «교보 글꼴»). 파일이 없는 빌드(CI · 파일 없는 개발 PC)에서는 null → 부르는 쪽이 기기 글꼴을 쓴다.
 *
 * 굵기는 1개(Normal)뿐이다. Typeface 하나로 묶지 않고 Font(path, assets, weight)로 만든다. 손글씨 자리는 [inHandwriting]이
 * 굵기 · 기울임을 Normal로 고정해 합성 굵기 · 기울임을 쓰지 않는다(예외: 문장 찾기의 «찾은 말» 강조 굵게 — 표시용).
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

  /**
   * 넣는 범위(비교판 TASK-2026-1204 완료 조건 5). 빌드 속성 -Pkyobo.scope=quote|quote_note|all 로 바꿔 그린다.
   * QUOTE = 밑줄 문장만 · QUOTE_NOTE = 문장 + 내 메모 + 앱 이름 · ALL = 앱 전체(Typography 전부).
   */
  enum class Scope { QUOTE, QUOTE_NOTE, ALL }

  fun scopeOf(name: String): Scope = Scope.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Scope.QUOTE_NOTE

  val scope: Scope get() = scopeOf(com.example.BuildConfig.KYOBO_SCOPE)
}

/** 밑줄 문장 자리의 글꼴. 손글씨가 없으면 null(= 스타일의 기기 글꼴). */
@Composable
@ReadOnlyComposable
fun quoteFont(): FontFamily? = LocalHandwritingFont.current

/** 내 메모 · 앱 이름 자리의 글꼴. 범위가 QUOTE면 null. */
@Composable
@ReadOnlyComposable
fun noteFont(): FontFamily? = LocalHandwritingFont.current?.takeIf { HandwritingFont.scope != HandwritingFont.Scope.QUOTE }

/** 손글씨가 있으면 그 글꼴 · 보통 모양(합성 기울임 · 굵기 없이)으로 바꾼 스타일. 없으면 그대로. */
fun TextStyle.inHandwriting(family: FontFamily?): TextStyle =
  if (family == null) this else copy(fontFamily = family, fontStyle = FontStyle.Normal, fontWeight = FontWeight.Normal)

/** ALL 범위: Typography의 모든 스타일을 손글씨로. */
fun Typography.inHandwriting(family: FontFamily): Typography = copy(
  displayLarge = displayLarge.copy(fontFamily = family), displayMedium = displayMedium.copy(fontFamily = family),
  displaySmall = displaySmall.copy(fontFamily = family), headlineLarge = headlineLarge.copy(fontFamily = family),
  headlineMedium = headlineMedium.copy(fontFamily = family), headlineSmall = headlineSmall.copy(fontFamily = family),
  titleLarge = titleLarge.copy(fontFamily = family), titleMedium = titleMedium.copy(fontFamily = family),
  titleSmall = titleSmall.copy(fontFamily = family), bodyLarge = bodyLarge.copy(fontFamily = family),
  bodyMedium = bodyMedium.copy(fontFamily = family), bodySmall = bodySmall.copy(fontFamily = family),
  labelLarge = labelLarge.copy(fontFamily = family), labelMedium = labelMedium.copy(fontFamily = family),
  labelSmall = labelSmall.copy(fontFamily = family),
)
