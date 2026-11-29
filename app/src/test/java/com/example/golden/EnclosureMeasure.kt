package com.example.golden

import com.example.data.ocr.EnclosureDetector
import com.example.data.ocr.UnderlinePreselect
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * 둘레 규칙([EnclosureDetector] — 4번째 빌드 ① · 앱 미연결) 측정. 정답 = 정답 파일의 주석 `#mark <줄> box|circle <조각>`
 * (밑줄 정답 [marks]와 따로 적어 둔 둘레 어절). 주석이 없는 장에서 켠 어절은 모두 오검출(기준 11장은 0이어야 함).
 * 판정은 [AppWordMeasure.align]과 같은 글자 맞춤 — 엔진 어절 상자 그대로 · 줄 높이 = [UnderlinePreselect.clusterLines] 줄 상자 높이.
 */
object EnclosureMeasure {

    /** [missWhy] = 놓친 둘레 정답 어절이 걸린 엔진 어절의 떨어진 까닭 수([EnclosureDetector.Probe] 이름 → 수). */
    data class Result(
        val tp: Int, val fp: Int, val fn: Int, val lit: Int, val missWhy: Map<String, Int> = emptyMap(),
        /** 놓친 둘레 정답 어절(줄 · 어절 번호) → 그 어절에 걸린 엔진 어절마다의 위 변 단계 진단([EnclosureStages]). 기본값 측정에서만 채운다. */
        val stages: List<Pair<Pair<Int, Int>, EnclosureStages.Row>> = emptyList(),
        /** 둘레 정답이 아닌 본문 엔진 어절의 위 변 줄기 길이(×H) — (지우기 전, 뒤) · 대조군. */
        val controlRuns: List<Pair<Double, Double>> = emptyList(),
        /** 한 가지씩 푼 변형([EnclosureStages.RELAX]) → (맞음, 오검출 = 본문 안 틀린 어절 + 본문 밖 켠 엔진 어절). */
        val relaxScore: Map<String, Pair<Int, Int>> = emptyMap(),
        /** 후보 ① · ② 측정 행([EnclosureStages.CANDIDATES]) → (맞음, 오검출 — [relaxScore]와 같은 셈). */
        val candidateScore: Map<String, Pair<Int, Int>> = emptyMap(),
        /** 둘레 정답 어절 수(맞음 n / 이 수). */
        val truthCount: Int = 0,
    )

    /** 다듬기 변형(측정 표에 나란히). 첫 행 = 지금 기본값. */
    val VARIANTS: List<Pair<String, EnclosureDetector.Params>> = EnclosureDetector.Params().let { d ->
        listOf(
            "지금 기본값" to d,
            "윗줄 · 아랫줄 지우기 0.45H" to d.copy(otherLineShrinkRatio = 0.45),
            "윗줄 · 아랫줄 안 지움" to d.copy(otherLineShrinkRatio = 1.0),
            "위 · 아래 띠 가로 80%" to d.copy(sideSpan = 0.8),
            "어두움 0.25" to d.copy(darkRatio = 0.25),
            "안 지움 + 띠 80%" to d.copy(otherLineShrinkRatio = 1.0, sideSpan = 0.8),
            "안 지움 + 띠 80% + 어두움 0.25" to d.copy(otherLineShrinkRatio = 1.0, sideSpan = 0.8, darkRatio = 0.25),
            "지우기 0.45H + 띠 80% + 어두움 0.25" to d.copy(otherLineShrinkRatio = 0.45, sideSpan = 0.8, darkRatio = 0.25),
        )
    }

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

    /**
     * [diagOut]이 있으면(레포 밖 폴더만) 놓친 둘레 어절마다 잉크 창 그림을 쓴다: 검정 = 잉크 · 연회색 = 지운 어절 안쪽 · 흰색 = 종이 ·
     * 빨강 테 = 그 어절 상자. 파일 이름 = `<자료 id>.encl.<엔진 어절 순번>.png`(글 0).
     */
    fun run(
        g: GoldenSet.Golden, goldenText: String, gray: IntArray, w: Int, h: Int, tsv: String,
        params: EnclosureDetector.Params = EnclosureDetector.Params(), diagOut: File? = null
    ): Result {
        val words = GoldenSet.readWords(tsv, minConf = Double.NEGATIVE_INFINITY, filterHeight = false)
        val boxes = words.map { it.box }
        val lines = UnderlinePreselect.clusterLines(boxes, UnderlinePreselect.keptWords(boxes))
        val lineH = IntArray(boxes.size) { 0 }
        for (l in lines) for (wi in l.words) lineH[wi] = l.box.height
        val lit = EnclosureDetector.enclosed(gray, w, h, boxes, lineH.toList(), params)
        val glines = lines.map { l -> GoldenSet.Line(l.box, l.words.map { words[it] }) }
        val match = GoldenSet.matchLines(g.page, glines)
        fun predictedOf(on: BooleanArray): Set<Pair<Int, Int>> {
            val out = mutableSetOf<Pair<Int, Int>>()
            for ((i, li) in match.withIndex()) {
                if (li == null) continue
                val gold = GoldenSet.normalize(g.page[i]).trim().split(Regex("\\s+"))
                val eng = lines[li].words
                for (k in AppWordMeasure.align(gold, eng.map { words[it].text }, eng.map { on[it] }).tokens) out += (i + 1) to k
            }
            return out
        }
        val predicted = predictedOf(lit)
        val t = truth(g, goldenText)
        val missed = t - predicted
        val why = mutableMapOf<String, Int>()
        val isDefault = params == EnclosureDetector.Params()
        val stages = mutableListOf<Pair<Pair<Int, Int>, EnclosureStages.Row>>()
        for ((i, li) in match.withIndex()) {
            if (li == null) continue
            val gold = GoldenSet.normalize(g.page[i]).trim().split(Regex("\\s+"))
            val eng = lines[li].words
            for (e in eng.indices) {
                val one = BooleanArray(eng.size).also { it[e] = true }.toList()
                val tok = AppWordMeasure.align(gold, eng.map { words[it].text }, one).tokens.map { (i + 1) to it }.firstOrNull { it in missed }
                if (tok == null) continue
                val p = EnclosureDetector.probe(gray, w, h, boxes, eng[e], lineH[eng[e]], params)
                why[p.name] = (why[p.name] ?: 0) + 1
                if (isDefault) EnclosureStages.analyze(gray, w, h, boxes, eng[e], lineH[eng[e]])?.let { stages += tok to it }
                if (diagOut != null) drawWindow(gray, w, h, boxes, eng[e], lineH[eng[e]], params, File(diagOut, "${g.id}.encl.${eng[e]}.png"))
            }
        }
        if (!isDefault) return Result((predicted intersect t).size, (predicted - t).size, missed.size, lit.count { it }, why)
        // 대조군 = 본문 줄 엔진 어절 가운데 둘레 정답에 걸리지 않은 것.
        val truthEngine = mutableSetOf<Int>()
        for ((i, li) in match.withIndex()) {
            if (li == null) continue
            val gold = GoldenSet.normalize(g.page[i]).trim().split(Regex("\\s+"))
            val eng = lines[li].words
            for (e in eng.indices) {
                val one = BooleanArray(eng.size).also { it[e] = true }.toList()
                if (AppWordMeasure.align(gold, eng.map { words[it].text }, one).tokens.any { (i + 1) to it in t }) truthEngine += eng[e]
            }
        }
        val bodyWords = match.filterNotNull().flatMap { lines[it].words }.toSet()
        val control = (bodyWords - truthEngine).mapNotNull { EnclosureStages.analyze(gray, w, h, boxes, it, lineH[it])?.let { r -> r.rawRunH to r.erasedRunH } }
        fun score(k: EnclosureStages.Knobs): Pair<Int, Int> {
            val on = BooleanArray(boxes.size) { EnclosureStages.probeWith(gray, w, h, boxes, it, lineH[it], k) == EnclosureDetector.Probe.ENCLOSED }
            val pr = predictedOf(on)
            return (pr intersect t).size to ((pr - t).size + on.indices.count { on[it] && it !in bodyWords })
        }
        val relax = EnclosureStages.RELAX.associate { (name, k) -> name to score(k) }
        val candidates = EnclosureStages.CANDIDATES.associate { (name, k) -> name to score(k) }
        // 후보 ② 오검출 꼴 보기(레포 밖 폴더만): 정답에 걸리지 않은 켠 엔진 어절의 잉크 창(자기 상자 지움 그림 · 글 0) — `<자료 id>.cand.<행 번호>.<엔진 어절 순번>.png`
        if (diagOut != null) for ((ci, nk) in EnclosureStages.CANDIDATES.withIndex()) {
            if (!nk.second.hole) continue
            for (j in boxes.indices) {
                if (j in truthEngine || EnclosureStages.probeWith(gray, w, h, boxes, j, lineH[j], nk.second) != EnclosureDetector.Probe.ENCLOSED) continue
                drawWindow(gray, w, h, boxes, j, lineH[j], nk.second.p, File(diagOut, "${g.id}.cand.$ci.$j.png"))
            }
        }
        return Result((predicted intersect t).size, (predicted - t).size, missed.size, lit.count { it }, why, stages, control, relax, candidates, t.size)
    }

    private fun drawWindow(gray: IntArray, w: Int, h: Int, boxes: List<com.example.data.ocr.UnderlineDetector.Box>, i: Int, lh: Int, p: EnclosureDetector.Params, out: File) {
        val win = EnclosureDetector.inkWindow(gray, w, h, boxes, i, lh, p) ?: return
        val img = BufferedImage(win.w, win.h, BufferedImage.TYPE_INT_RGB)
        for (k in win.ink.indices) {
            val c = when { win.ink[k] -> 0x000000; win.erased[k] -> 0xD0D0D0; else -> 0xFFFFFF }
            img.setRGB(k % win.w, k / win.w, c)
        }
        val b = boxes[i]
        for (x in b.left until b.right) for (y in listOf(b.top, b.bottom - 1)) {
            val xx = x - win.left; val yy = y - win.top
            if (xx in 0 until win.w && yy in 0 until win.h) img.setRGB(xx, yy, 0xFF0000)
        }
        for (y in b.top until b.bottom) for (x in listOf(b.left, b.right - 1)) {
            val xx = x - win.left; val yy = y - win.top
            if (xx in 0 until win.w && yy in 0 until win.h) img.setRGB(xx, yy, 0xFF0000)
        }
        out.parentFile?.mkdirs()
        ImageIO.write(img, "png", out)
    }
}
