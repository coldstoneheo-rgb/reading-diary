package com.example.golden

import com.example.data.ocr.EnclosureDetector
import com.example.data.ocr.EnclosureDetector.Probe
import com.example.data.ocr.UnderlineDetector.Box
import org.junit.Assert.assertEquals
import org.junit.Test

/** 후보 ① 세로 기둥 · ② 닫힌 고리 손잡이(측정 전용)를 지어낸 합성 견본으로 고정한다(순수 JVM · 실사진 0). */
class EnclosureStagesTest {

  private val w = 600
  private val h = 320

  private fun fill(img: IntArray, b: Box, v: Int) {
    for (y in b.top until b.bottom) for (x in b.left until b.right) if (x in 0 until w && y in 0 until h) img[y * w + x] = v
  }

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

  private val words = listOf(Box(50, 40, 150, 80), Box(170, 40, 270, 80), Box(290, 40, 390, 80)) +
    listOf(Box(50, 140, 150, 180), Box(170, 140, 270, 180), Box(290, 140, 390, 180))
  private val target = 4

  private fun page(): IntArray = IntArray(w * h) { 200 }.also { img -> words.forEach { glyphWord(img, it) } }

  private fun probe(img: IntArray, k: EnclosureStages.Knobs) = EnclosureStages.probeWith(img, w, h, words, target, 40, k)

  private val base = EnclosureStages.Knobs()
  private val pillar = EnclosureStages.Knobs(pillar = true)
  private val hole = EnclosureStages.Knobs(hole = true)

  @Test
  fun knobsOff_matchDetector() {
    val cases = listOf(
      page().also { rect(it, Box(160, 130, 280, 190)) },
      page().also { rect(it, Box(190, 120, 250, 200)) },
      page().also { fill(it, Box(160, 186, 280, 189), 90) },
      page(),
    )
    for (img in cases) for (i in words.indices) {
      assertEquals(EnclosureDetector.probe(img, w, h, words, i, 40), EnclosureStages.probeWith(img, w, h, words, i, 40, base))
    }
  }

  @Test
  fun ringWithSidesInsideBox_onlyPillarLightsIt() {
    // 옆 변이 어절 상자 안을 지나고 상자 위아래로 0.5H 벗어난 네모(이 쪽 «(e) 상자 안을 지남»의 꼴)
    val img = page().also { rect(it, Box(190, 120, 250, 200)) }
    // 기본: 옆 변이 자기 상자 안쪽에서 지워져 아래 변 덩어리가 위 띠까지 못 감(실자료 사진 T1 · T5 · T6과 같은 NO_TOP)
    assertEquals(Probe.NO_TOP, probe(img, base))
    assertEquals(Probe.ENCLOSED, probe(img, pillar))
  }

  @Test
  fun ringOutsideBox_holeLightsIt() {
    val img = page().also { rect(it, Box(160, 130, 280, 190)) }
    assertEquals(Probe.ENCLOSED, probe(img, hole))
  }

  @Test
  fun underlineOnly_noCandidateLights() {
    val img = page().also { fill(it, Box(160, 186, 280, 189), 90) }
    for (k in EnclosureStages.CANDIDATES.map { it.second }) assertEquals(false, probe(img, k) == Probe.ENCLOSED)
  }

  @Test
  fun underlinesAboveAndBelow_noCandidateLights() {
    // 윗줄 밑줄 + 이 줄 밑줄(세로 획 없음) — 기둥도 닫힌 고리도 아니다
    val img = page().also { fill(it, Box(40, 86, 400, 89), 90); fill(it, Box(40, 186, 400, 189), 90) }
    for (k in EnclosureStages.CANDIDATES.map { it.second }) assertEquals(false, probe(img, k) == Probe.ENCLOSED)
  }
}
