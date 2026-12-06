package com.example.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.isSpecified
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

/**
 * 글꼴을 아직 읽는 중인가(켠 직후 · 상한 [HandwritingFont.PENDING_CAP_MS]까지). 이 동안 손글씨 자리는 기기 글꼴로 그리지 않고
 * 자리만 지킨 채 비워 둔다 → 준비되면 손글씨로 «나타난다»(기기 글꼴 → 손글씨로 «바뀌는» 프레임 0). 기본 false(시험 · 미리보기).
 */
val LocalHandwritingPending = staticCompositionLocalOf { false }

object HandwritingFont {
  const val ASSET_DIR = "fonts"

  /** 손글씨 자리를 비워 두는 상한(에뮬레이터 실측 읽기 1.3 ~ 2.9초). 넘으면 기기 글꼴로 먼저 보이고 다 읽으면 바뀐다. */
  const val PENDING_CAP_MS = 3_000L

  /** 같은 sp에서 손글씨가 기기 글꼴보다 작고 가늘게 읽혀(비교판 1.0배) 손글씨 자리만 키우는 배율. 줄 높이도 같이. */
  const val SIZE_BOOST = 1.15f

  /** 손글씨 자리를 비워 둘지. 순수 함수 — JVM 시험. */
  fun hideWhilePending(pending: Boolean, slotUsesHandwriting: Boolean): Boolean = pending && slotUsesHandwriting

  /** 공식 배포 파일 이름(개명 금지 · app/build.gradle.kts kyoboFontName과 같다). */
  const val FILE_NAME = "KyoboHandwriting2020pdy.otf"

  /**
   * assets/fonts/ 목록에서 교보 파일을 이름이 정확히 같을 때만 고른다. 다른 글꼴이 assets/fonts에 들어와도 손글씨 자리에
   * 쓰지 않는다. 없으면 null. 순수 함수 — JVM 시험.
   */
  fun pickAsset(names: Array<String>?): String? =
    names?.firstOrNull { it == FILE_NAME }?.let { "$ASSET_DIR/$it" }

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

/** 손글씨가 있으면 그 글꼴 · 보통 모양(합성 기울임 · 굵기 없이) · [HandwritingFont.SIZE_BOOST] 크기로 바꾼 스타일. 없으면 그대로. */
fun TextStyle.inHandwriting(family: FontFamily?): TextStyle =
  if (family == null) this else handwritingSized().copy(fontFamily = family, fontStyle = FontStyle.Normal, fontWeight = FontWeight.Normal)

/** 손글씨 자리 크기(글자 · 줄 높이 [HandwritingFont.SIZE_BOOST]배). 순수 함수 — JVM 시험. */
fun TextStyle.handwritingSized(): TextStyle = copy(
  fontSize = if (fontSize.isSpecified) fontSize * HandwritingFont.SIZE_BOOST else fontSize,
  lineHeight = if (lineHeight.isSpecified) lineHeight * HandwritingFont.SIZE_BOOST else lineHeight,
)

/**
 * 메모 · 앱 이름 자리를 비워 두는 동안에도 손글씨 크기 · 줄 높이로 자리를 잡는다 → 나타날 때 아래 줄(«전체 내역»)이 밀리지 않는다
 * (에뮬레이터 기록: 보정 전 약 2dp 밀림). [hideWhileNoteFontLoads]와 짝.
 */
@Composable
fun TextStyle.reserveNoteSlot(): TextStyle =
  if (HandwritingFont.hideWhilePending(LocalHandwritingPending.current, HandwritingFont.scope != HandwritingFont.Scope.QUOTE)) handwritingSized() else this

/** 메모 · 앱 이름 자리: 글꼴을 읽는 동안 기기 글꼴로 그리지 않고 자리만 지킨다(투명). 범위가 QUOTE면 이 자리는 기기 글꼴이라 그대로. */
@Composable
fun Modifier.hideWhileNoteFontLoads(): Modifier =
  if (HandwritingFont.hideWhilePending(LocalHandwritingPending.current, HandwritingFont.scope != HandwritingFont.Scope.QUOTE)) alpha(0f) else this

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
