package com.example.golden

import com.example.data.ocr.EnclosureDetector
import com.example.data.ocr.UnderlinePreselect

/**
 * 둘레 규칙([EnclosureDetector] — 4번째 빌드 ① · 앱 미연결) 측정. 정답 = 정답 파일의 주석 `#mark <줄> box|circle <조각>`
 * (밑줄 정답 [marks]와 따로 적어 둔 둘레 어절). 주석이 없는 장에서 켠 어절은 모두 오검출(기준 11장은 0이어야 함).
 * 판정은 [AppWordMeasure.align]과 같은 글자 맞춤 — 엔진 어절 상자 그대로 · 줄 높이 = [UnderlinePreselect.clusterLines] 줄 상자 높이.
 */
object EnclosureMeasure {

    /** [missWhy] = 놓친 둘레 정답 어절이 걸린 엔진 어절의 떨어진 까닭 수([EnclosureDetector.Probe] 이름 → 수). */
    data class Result(val tp: Int, val fp: Int, val fn: Int, val lit: Int, val missWhy: Map<String, Int> = emptyMap())

    /** `#mark` 주석의 둘레 어절(줄 번호 1부터 · 어절 번호 0부터). 물결선(wavy) 등 다른 종류는 뺀다. */
    fun truth(g: GoldenSet.Golden, goldenText: String): Set<Pair<Int, Int>> {
        val out = mutableSetOf<Pair<Int, Int>>()
        for (raw in goldenText.lines()) {
            val m = Regex("""^#mark\s+(\d+)\s+(box|circle)\s+(.+)$""").find(raw.trim()) ?: continue
            val line = m.groupValues[1].toInt()
            val tokens = GoldenSet.normalize(g.page[line - 1]).trim().split(Regex("\\s+"))
            val frag = GoldenSet.normalize(m.groupValues[3]).trim().split(Regex("\\s+"))
            val at = (0..tokens.size - frag.size).firstOrNull { s -> frag.indices.all { tokens[s + it] == frag[it] } } ?: continue
            for (k in frag.indices) out += line to (at + k)
        }
        return out
    }

    fun run(g: GoldenSet.Golden, goldenText: String, gray: IntArray, w: Int, h: Int, tsv: String): Result {
        val words = GoldenSet.readWords(tsv, minConf = Double.NEGATIVE_INFINITY, filterHeight = false)
        val boxes = words.map { it.box }
        val lines = UnderlinePreselect.clusterLines(boxes, UnderlinePreselect.keptWords(boxes))
        val lineH = IntArray(boxes.size) { 0 }
        for (l in lines) for (wi in l.words) lineH[wi] = l.box.height
        val lit = EnclosureDetector.enclosed(gray, w, h, boxes, lineH.toList())
        val glines = lines.map { l -> GoldenSet.Line(l.box, l.words.map { words[it] }) }
        val match = GoldenSet.matchLines(g.page, glines)
        val predicted = mutableSetOf<Pair<Int, Int>>()
        for ((i, li) in match.withIndex()) {
            if (li == null) continue
            val gold = GoldenSet.normalize(g.page[i]).trim().split(Regex("\\s+"))
            val eng = lines[li].words
            for (k in AppWordMeasure.align(gold, eng.map { words[it].text }, eng.map { lit[it] }).tokens) predicted += (i + 1) to k
        }
        val t = truth(g, goldenText)
        val missed = t - predicted
        val why = mutableMapOf<String, Int>()
        for ((i, li) in match.withIndex()) {
            if (li == null) continue
            val gold = GoldenSet.normalize(g.page[i]).trim().split(Regex("\\s+"))
            val eng = lines[li].words
            for (e in eng.indices) {
                val one = BooleanArray(eng.size).also { it[e] = true }.toList()
                val hit = AppWordMeasure.align(gold, eng.map { words[it].text }, one).tokens.any { (i + 1) to it in missed }
                if (!hit) continue
                val p = EnclosureDetector.probe(gray, w, h, boxes, eng[e], lineH[eng[e]])
                why[p.name] = (why[p.name] ?: 0) + 1
            }
        }
        return Result((predicted intersect t).size, (predicted - t).size, missed.size, lit.count { it }, why)
    }
}
