package com.example

import com.example.data.ocr.EnclosureDetector
import com.example.data.ocr.UnderlineDetector.Box
import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** 지어낸 합성 견본으로 «두른 어절» 규칙을 고정한다(순수 JVM · 실사진 0). */
class EnclosureDetectorTest {

  private val w = 600
  private val h = 320
  private val paper = 200

  private fun canvas() = IntArray(w * h) { paper }
  private fun fill(img: IntArray, b: Box, v: Int) {
    for (y in b.top until b.bottom) for (x in b.left until b.right) if (x in 0 until w && y in 0 until h) img[y * w + x] = v
  }

  /** 글자 대신 «획 모양» 블록(가로획 3 + 세로획 1). */
  private fun glyphWord(img: IntArray, b: Box) {
    for (yy in listOf(b.top, b.top + b.height / 2, b.bottom - 4)) fill(img, Box(b.left, yy, b.right, yy + 4), 30)
    fill(img, Box(b.left + b.width / 2, b.top, b.left + b.width / 2 + 5, b.bottom), 30)
  }

  private fun rect(img: IntArray, b: Box, v: Int = 90, t: Int = 3) {
    fill(img, Box(b.left, b.top, b.right, b.top + t), v)
    fill(img, Box(b.left, b.bottom - t, b.right, b.bottom), v)
    fill(img, Box(b.left, b.top, b.left + t, b.bottom), v)
    fill(img, Box(b.right - t, b.top, b.right, b.bottom), v)
  }

  /** 타원(가운데 cx,cy · 반지름 a,b). [gapDeg]만큼 위쪽 가운데(240° ~)를 비운다(덜 닫은 동그라미 · 화면 좌표라 270° = 위). */
  private fun ellipse(img: IntArray, cx: Int, cy: Int, a: Int, b: Int, gapDeg: Int = 0) {
    for (t in 0 until 3600) {
      val deg = t / 10.0
      if (gapDeg > 0 && deg in 240.0..(240.0 + gapDeg)) continue
      val r = Math.toRadians(deg)
      val x = (cx + a * Math.cos(r)).toInt()
      val y = (cy + b * Math.sin(r)).toInt()
      for (dx in -1..1) for (dy in -1..1) if (x + dx in 0 until w && y + dy in 0 until h) img[(y + dy) * w + x + dx] = 90
    }
  }

  private val l1 = listOf(Box(50, 40, 150, 80), Box(170, 40, 270, 80), Box(290, 40, 390, 80))
  private val l2 = listOf(Box(50, 140, 150, 180), Box(170, 140, 270, 180), Box(290, 140, 390, 180))
  private val words = l1 + l2
  private val hs = List(6) { 40 }

  private fun page(): IntArray = canvas().also { img -> words.forEach { glyphWord(img, it) } }
  private fun lit(img: IntArray) = EnclosureDetector.enclosed(img, w, h, words, hs)

  @Test
  fun boxAroundOneWord_lightsOnlyThatWord() {
    val img = page()
    rect(img, Box(160, 30, 280, 90))
    assertArrayEquals(booleanArrayOf(false, true, false, false, false, false), lit(img))
  }

  @Test
  fun boxAroundTwoWords_lightsBoth() {
    val img = page()
    rect(img, Box(40, 128, 280, 192)) // 아랫줄 첫째 · 둘째 어절을 한 번에 두른 네모
    assertArrayEquals(booleanArrayOf(false, false, false, true, true, false), lit(img))
  }

  @Test
  fun ellipseAroundOneWord_lightsOnlyThatWord() {
    val img = page()
    ellipse(img, 220, 160, 66, 32) // 상자 모서리를 스치는 타원(모서리 안쪽 가장자리를 지난다)
    assertArrayEquals(booleanArrayOf(false, false, false, false, true, false), lit(img))
  }

  @Test
  fun underlinesOnly_evenOnTightConsecutiveLines_lightNothing() {
    // 줄 간격이 좁아 윗줄 밑줄이 아랫줄 어절 위 띠에, 아랫줄 밑줄이 아래 띠에 든다 — 옆변이 없으니 두른 것이 아니다.
    val a = listOf(Box(50, 40, 150, 80), Box(170, 40, 270, 80), Box(290, 40, 390, 80))
    val b = listOf(Box(50, 96, 150, 136), Box(170, 96, 270, 136), Box(290, 96, 390, 136))
    val img = canvas()
    (a + b).forEach { glyphWord(img, it) }
    fill(img, Box(48, 84, 392, 87), 60)
    fill(img, Box(48, 140, 392, 143), 60)
    assertArrayEquals(BooleanArray(6), EnclosureDetector.enclosed(img, w, h, a + b, List(6) { 40 }))
  }

  @Test
  fun frameAroundSeveralLines_isNotAnEnclosure() {
    // 여러 줄을 두른 글상자 테두리(창 밖까지 번짐) — 어느 어절도 켜지 않는다.
    val img = page()
    rect(img, Box(30, 20, 410, 200), v = 120)
    assertArrayEquals(BooleanArray(6), lit(img))
  }

  @Test
  fun openCircle_isNotAnEnclosure() {
    // 위쪽 가운데를 70° 비운 동그라미 — 위 띠에 닿지 않아 두른 것으로 보지 않는다.
    val img = page()
    ellipse(img, 220, 160, 66, 32, gapDeg = 70)
    assertArrayEquals(BooleanArray(6), lit(img))
  }

  @Test
  fun faintBleedThroughRing_isNotInk() {
    // 종이보다 20 어두운 옅은 고리(뒷장 비침)는 잉크 문턱(0.35 × 170) 아래.
    val img = page()
    rect(img, Box(160, 30, 280, 90), v = paper - 20)
    assertArrayEquals(BooleanArray(6), lit(img))
  }
}
