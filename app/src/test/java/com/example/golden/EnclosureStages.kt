package com.example.golden

import com.example.data.ocr.EnclosureDetector
import com.example.data.ocr.UnderlineDetector.Box

/**
 * 둘레 규칙 «위 변을 못 봄» 단계 진단(측정 전용 · 앱 경로 0 · [EnclosureDetector] 기본값은 그대로).
 * 놓친 둘레 어절의 엔진 어절마다 위 변이 어느 단계에서 떨어지는지 수로만 낸다(좌표 · 글 0).
 *
 * 단계(위 변 = 상자 위쪽 [EnclosureDetector.Params.bandRatio]H 띠 ~ 상자 안 가장자리 edge까지의 행에서 가장 긴 가로 잉크 줄기):
 * - S1 잉크: 지우기 전 잉크(어두움 문턱만)에서 위 변 줄기 길이(×H) — 문턱에서 이미 사라졌는지(가설 a).
 * - S2 지운 뒤: 어절 상자 안쪽을 지운 잉크에서 같은 길이 — 윗줄 · 아랫줄 · 자기 상자 지우기로 끊겼는지(가설 b).
 * - S3 가운데: 지운 뒤 줄기가 위 띠의 가로 가운데 [EnclosureDetector.Params.sideSpan] 열에 걸치는지(가설 d).
 * - S4 이어짐: 아래 띠에서 시작한 덩어리가 위 띠에 닿는지([probeWith] 결과가 NO_TOP가 아님).
 * - S5 창 안: 그 덩어리가 창 가장자리에 닿지 않는지(가설 c = 윗줄 글자와 붙어 번짐).
 * 한 가지씩만 푼 판정([relax])도 함께 낸다 — 어느 하나만 풀어 위 띠에 닿으면 그 단계가 막은 것이다.
 */
object EnclosureStages {

    /** 판정 손잡이(측정 전용). [topSpan] = 위 · 아래 띠 가로 몫 · [eraseOwn] = 자기 상자 안쪽 지우기 · [ignoreBorder] = 창 가장자리 무시. */
    data class Knobs(
        val p: EnclosureDetector.Params = EnclosureDetector.Params(),
        val topSpan: Double = p.sideSpan,
        val eraseOwn: Boolean = true,
        val ignoreBorder: Boolean = false,
        /** 후보 ①: 자기 상자를 위아래로 가로지르는 세로 잉크 기둥을 지우지 않고 «옆 변»으로 센다([pillars]). */
        val pillar: Boolean = false,
        /** 후보 ②: 자기 상자를 지우지 않은 잉크에서 그 어절 가운데를 품은 닫힌 종이 구멍을 찾는다([hasHole]). */
        val hole: Boolean = false,
    )

    /**
     * 후보 ① · ② 측정 행(측정 전용 · 기본값 off · 앱 경로 0). {기본 · ① · ② · ①+②} × 어두움 {0.35 · 0.25 · 0.20}.
     * 첫 행 = 지금 기본값과 같은 판정([EnclosureDetector.probe]와 같은 계산).
     */
    val CANDIDATES: List<Pair<String, Knobs>> = EnclosureDetector.Params().let { d ->
        listOf(0.35, 0.25, 0.20).flatMap { dark ->
            val p = d.copy(darkRatio = dark)
            val s = " · 어두움 ${"%.2f".format(java.util.Locale.ROOT, dark)}"
            listOf(
                "기본$s" to Knobs(p),
                "①$s" to Knobs(p, pillar = true),
                "②$s" to Knobs(p, hole = true),
                "①+②$s" to Knobs(p, pillar = true, hole = true),
            )
        }
    }

    /** 한 가지씩 푼 변형. 이름은 표 머리에 그대로 쓴다. */
    val RELAX: List<Pair<String, Knobs>> = EnclosureDetector.Params().let { d ->
        listOf(
            "(d) 위 띠 전체 폭" to Knobs(d, topSpan = 1.0),
            "(e) 자기 상자 안 지움" to Knobs(d, eraseOwn = false),
            "(b) 윗줄 · 아랫줄 안 지움" to Knobs(d.copy(otherLineShrinkRatio = 1.0)),
            "(a) 어두움 0.20" to Knobs(d.copy(darkRatio = 0.20)),
            "(c) 창 가장자리 무시" to Knobs(d, ignoreBorder = true),
            "모두 풂" to Knobs(d.copy(otherLineShrinkRatio = 1.0, darkRatio = 0.20), topSpan = 1.0, eraseOwn = false, ignoreBorder = true),
        )
    }

    /**
     * 엔진 어절 하나의 진단. [rawRunH] · [erasedRunH] = 위 변 줄기 길이(×H) · [runOverWord] = 지운 뒤 줄기가 어절 폭에서 차지한 몫 ·
     * [runFrom] · [runTo] = 그 줄기의 어절 안 가로 위치(0 = 상자 왼쪽 · 1 = 오른쪽, 밖이면 0 미만 · 1 초과) · [centerHit] = S3 ·
     * [base] = 기본 판정 · [relaxed] = 변형 이름 → 판정.
     */
    data class Row(
        val rawRunH: Double, val erasedRunH: Double, val runOverWord: Double, val runFrom: Double, val runTo: Double,
        val centerHit: Boolean, val base: EnclosureDetector.Probe, val relaxed: Map<String, EnclosureDetector.Probe>,
        /** 후보 진단: 어절 상자 높이 ×H · 찾은 기둥 수(어두움 0.35) · 상자 안 열에서 가장 긴 세로 잉크(±0.1H) 길이 ×H와 그 줄기가 상자 위 · 아래로 벗어난 길이 ×H. */
        val boxHH: Double = 0.0, val pillarCount: Int = 0, val colRunH: Double = 0.0, val colAboveH: Double = 0.0, val colBelowH: Double = 0.0,
        /** 후보 행 이름 → 판정(어두움 0.35 · 0.25의 ① · ②). */
        val cand: Map<String, EnclosureDetector.Probe> = emptyMap(),
    )

    /** 진단 표에 싣는 후보 행. */
    val CAND_DIAG: List<String> = listOf("① · 어두움 0.35", "② · 어두움 0.35", "① · 어두움 0.25", "② · 어두움 0.25")

    /** 상자 안 열마다 ±0.1H 안 잉크가 이어진 세로 줄기(상자 위아래 0.8H까지) 가운데 가장 긴 것 — (길이, 시작 y, 끝 y). */
    private fun longestColumn(full: Win, b: Box, h: Int, p: EnclosureDetector.Params): Triple<Int, Int, Int> {
        val tol = maxOf(1, (0.1 * h).toInt())
        val band = (p.bandRatio * h).toInt().coerceAtLeast(1)
        val y0 = maxOf(full.t, b.top - band); val y1 = minOf(full.t + full.h, b.bottom + band)
        var best = Triple(0, 0, 0)
        for (x in maxOf(full.l, b.left) until minOf(full.l + full.w, b.right)) {
            var start = -1
            for (y in y0..y1) {
                val ok = y < y1 && (maxOf(full.l, x - tol)..minOf(full.l + full.w - 1, x + tol)).any { xx -> full.ink[(y - full.t) * full.w + (xx - full.l)] }
                if (ok && start < 0) start = y
                if (!ok && start >= 0) {
                    if (y - start > best.first && start < b.bottom && y > b.top) best = Triple(y - start, start, y)
                    start = -1
                }
            }
        }
        return best
    }

    /** [otherLine] = 윗줄 · 아랫줄 어절 상자의 지운 안쪽(후보 ②가 구멍이 이웃 줄로 번졌는지 본다). */
    private class Win(val l: Int, val t: Int, val w: Int, val h: Int, val raw: BooleanArray, val ink: BooleanArray, val otherLine: BooleanArray)

    /** [EnclosureDetector.inkWindow]와 같은 계산에 손잡이를 더한 것 — 지우기 전 잉크([Win.raw])도 함께 낸다. */
    private fun window(gray: IntArray, width: Int, height: Int, words: List<Box>, i: Int, h: Int, k: Knobs): Win? {
        val p = k.p
        val b = words[i]
        if (h <= 0 || b.width <= 0 || b.height <= 0) return null
        val wx = (p.windowXRatio * h).toInt()
        val wy = (p.windowYRatio * h).toInt()
        val l = maxOf(0, b.left - wx)
        val t = maxOf(0, b.top - wy)
        val r = minOf(width, b.right + wx)
        val bt = minOf(height, b.bottom + wy)
        if (r - l < 3 || bt - t < 3) return null
        val ww = r - l
        val wh = bt - t
        val vals = IntArray(ww * wh) { q -> gray[(t + q / ww) * width + l + q % ww] }
        val paper = vals.copyOf().also { it.sort() }[((vals.size - 1) * 0.75).toInt()]
        val inkVals = ArrayList<Int>()
        for (y in b.top.coerceIn(0, height) until b.bottom.coerceIn(0, height)) for (x in b.left.coerceIn(0, width) until b.right.coerceIn(0, width)) inkVals += gray[y * width + x]
        if (inkVals.isEmpty()) return null
        inkVals.sort()
        val delta = paper - inkVals[((inkVals.size - 1) * 0.02).toInt()]
        if (delta < p.minDelta) return null
        val edge = (p.edgeRatio * h).toInt()
        val other = (p.otherLineShrinkRatio * h).toInt()
        val holes = words.withIndex().filter { (j, it) -> (k.eraseOwn || j != i) && it.right > l && it.left < r && it.bottom > t && it.top < bt }
            .map { (_, it) ->
                val cy = (it.top + it.bottom) / 2
                val same = cy in b.top until b.bottom
                val v = if (same) edge else maxOf(edge, other)
                Box(it.left + edge, it.top + v, it.right - edge, it.bottom - v) to same
            }
            .filter { it.first.width > 0 && it.first.height > 0 }
        val raw = BooleanArray(ww * wh) { q -> (paper - vals[q]).toDouble() / delta >= p.darkRatio }
        val otherLine = BooleanArray(ww * wh)
        val ink = BooleanArray(ww * wh) { q ->
            val x = l + q % ww
            val y = t + q / ww
            var erased = false
            for ((hb, same) in holes) {
                if (x >= hb.left && x < hb.right && y >= hb.top && y < hb.bottom) {
                    erased = true
                    if (!same) otherLine[q] = true
                }
            }
            raw[q] && !erased
        }
        return Win(l, t, ww, wh, raw, ink, otherLine)
    }

    /**
     * 위 변 줄기: 행 y(위 띠 ~ 상자 안 가장자리)마다 ±tol 행 안에 잉크가 있는 열을 가로로 잇고(빈칸 gap 열까지 허용),
     * 어절 상자 가로 ±0.5H 안에서 가장 긴 것. 돌려주는 값 = (길이 px, 시작 x, 끝 x).
     */
    private fun topRun(win: Win, mask: BooleanArray, b: Box, h: Int, p: EnclosureDetector.Params): Triple<Int, Int, Int> {
        val band = (p.bandRatio * h).toInt().coerceAtLeast(1)
        val edge = (p.edgeRatio * h).toInt()
        val tol = maxOf(1, (0.1 * h).toInt())
        val gap = maxOf(1, (0.08 * h).toInt())
        val x0 = maxOf(win.l, b.left - h / 2)
        val x1 = minOf(win.l + win.w, b.right + h / 2)
        var best = Triple(0, 0, 0)
        for (y in maxOf(win.t, b.top - band) until minOf(win.t + win.h, b.top + edge)) {
            var runStart = -1; var lastInk = -1
            for (x in x0 until x1) {
                var hit = false
                for (yy in maxOf(win.t, y - tol)..minOf(win.t + win.h - 1, y + tol)) {
                    if (mask[(yy - win.t) * win.w + (x - win.l)]) { hit = true; break }
                }
                if (hit) {
                    if (runStart < 0 || x - lastInk > gap + 1) runStart = x
                    lastInk = x
                    val len = lastInk - runStart + 1
                    if (len > best.first) best = Triple(len, runStart, lastInk + 1)
                }
            }
        }
        return best
    }

    /** [EnclosureDetector.probe]와 같은 판정에 손잡이를 더한 것. */
    fun probeWith(gray: IntArray, width: Int, height: Int, words: List<Box>, i: Int, h: Int, k: Knobs): EnclosureDetector.Probe {
        val p = k.p
        val b = words[i]
        val win = window(gray, width, height, words, i, h, k) ?: return EnclosureDetector.Probe.NO_CONTRAST
        val l = win.l; val t = win.t; val ww = win.w; val wh = win.h
        // 자기 상자를 지우지 않은 잉크(후보 ① 기둥 찾기 · 후보 ② 구멍 찾기)
        val full = if (k.pillar || k.hole) window(gray, width, height, words, i, h, k.copy(eraseOwn = false)) else null
        val pil = if (k.pillar && full != null) pillars(full, b, h) else emptyList()
        val pilTol = maxOf(1, (0.1 * h).toInt())
        val ink = if (pil.isEmpty() || full == null) win.ink else win.ink.copyOf().also { m ->
            for (r in pil) for (x in maxOf(l, r.first - pilTol)..minOf(l + ww - 1, r.last + pilTol)) for (y in maxOf(t, b.top) until minOf(t + wh, b.bottom)) {
                val q = (y - t) * ww + (x - l)
                if (full.ink[q]) m[q] = true
            }
        }
        fun pillarOf(x: Int, y: Int): Int = if (y < b.top || y >= b.bottom) -1 else pil.indexOfFirst { x >= it.first - pilTol && x <= it.last + pilTol }
        val holeHit = k.hole && full != null && hasHole(full, b, h, p)
        val band = (p.bandRatio * h).toInt().coerceAtLeast(1)
        val tx0 = b.left + (b.width * (1 - k.topSpan) / 2).toInt()
        val tx1 = b.right - (b.width * (1 - k.topSpan) / 2).toInt()
        val sy0 = b.top + (b.height * (1 - p.sideSpan) / 2).toInt()
        val sy1 = b.bottom - (b.height * (1 - p.sideSpan) / 2).toInt()
        fun inTop(x: Int, y: Int) = x in tx0 until tx1 && y >= b.top - band && y < b.top
        fun inBottom(x: Int, y: Int) = x in tx0 until tx1 && y >= b.bottom && y < b.bottom + band
        fun inLeft(x: Int, y: Int) = y in sy0 until sy1 && x < b.left
        fun inRight(x: Int, y: Int) = y in sy0 until sy1 && x >= b.right
        val seen = BooleanArray(ink.size)
        var best = EnclosureDetector.Probe.NO_BOTTOM
        for (start in ink.indices) {
            if (!ink[start] || seen[start] || !inBottom(l + start % ww, t + start / ww)) continue
            var top = false; var left = false; var right = false; var border = false
            val touched = mutableSetOf<Int>()
            val queue = ArrayDeque<Int>()
            queue.add(start); seen[start] = true
            while (queue.isNotEmpty()) {
                val q = queue.removeFirst()
                val cx = q % ww; val cy = q / ww
                val x = l + cx; val y = t + cy
                if (inTop(x, y)) top = true
                if (inLeft(x, y)) left = true
                if (inRight(x, y)) right = true
                if (pil.isNotEmpty()) pillarOf(x, y).takeIf { it >= 0 }?.let { touched += it }
                if (cx == 0 || cy == 0 || cx == ww - 1 || cy == wh - 1) border = true
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = cx + dx; val ny = cy + dy
                    if (nx < 0 || ny < 0 || nx >= ww || ny >= wh) continue
                    val nk = ny * ww + nx
                    if (seen[nk] || !ink[nk]) continue
                    seen[nk] = true
                    queue.add(nk)
                }
            }
            // 옆 변: 기본은 상자 밖 왼 · 오른 띠 둘 다. 후보 ①이 기둥을 찾았으면 «벽»(밖 왼 · 밖 오른 · 닿은 기둥마다 1) 둘 이상.
            val sides = if (touched.isEmpty()) left && right else (if (left) 1 else 0) + (if (right) 1 else 0) + touched.size >= 2
            val why = when {
                !top -> EnclosureDetector.Probe.NO_TOP
                !sides -> EnclosureDetector.Probe.NO_SIDES
                border && !k.ignoreBorder -> EnclosureDetector.Probe.TOO_BIG
                else -> return EnclosureDetector.Probe.ENCLOSED
            }
            if (why.ordinal > best.ordinal) best = why
        }
        return if (holeHit) EnclosureDetector.Probe.ENCLOSED else best
    }

    /**
     * 후보 ①: 자기 상자 안 열 x 가운데, 상자 위 0.2H ~ 아래 0.2H의 모든 행에 ±0.1H 안 잉크가 있는 열(자기 상자를 지우지 않은 [full] 잉크).
     * 이어진 열끼리 묶어 기둥 하나. 글자 획은 상자 위아래를 0.2H 넘게 벗어나지 않으므로 보통 기둥이 되지 않는다.
     */
    private fun pillars(full: Win, b: Box, h: Int): List<IntRange> {
        val ext = maxOf(1, (0.2 * h).toInt())
        val tol = maxOf(1, (0.1 * h).toInt())
        val y0 = b.top - ext
        val y1 = b.bottom + ext
        if (y0 < full.t || y1 > full.t + full.h) return emptyList()
        val x0 = maxOf(full.l, b.left)
        val x1 = minOf(full.l + full.w, b.right)
        val out = mutableListOf<IntRange>()
        var runStart = -1
        for (x in x0..x1) {
            val ok = x < x1 && (y0 until y1).all { y ->
                (maxOf(full.l, x - tol)..minOf(full.l + full.w - 1, x + tol)).any { xx -> full.ink[(y - full.t) * full.w + (xx - full.l)] }
            }
            if (ok && runStart < 0) runStart = x
            if (!ok && runStart >= 0) { out += runStart until x; runStart = -1 }
        }
        return out
    }

    /**
     * 후보 ②: [full](자기 상자를 지우지 않은 잉크)의 종이(잉크 아님) 4방향 덩어리 가운데 창 가장자리에 닿지 않고(닫힘) ·
     * 윗줄 · 아랫줄 상자의 지운 안쪽에 들지 않고 · 높이와 너비가 0.8H 이상이며 · 위아래가 상자 밖 띠([EnclosureDetector.Params.bandRatio]H) 안에 들고 ·
     * 바깥 틀이 그 어절 상자 가운데 점을 품는 것이 있는지.
     */
    private fun hasHole(full: Win, b: Box, h: Int, p: EnclosureDetector.Params): Boolean {
        val band = (p.bandRatio * h).toInt().coerceAtLeast(1)
        val min = (0.8 * h).toInt()
        val mx = (b.left + b.right) / 2
        val my = (b.top + b.bottom) / 2
        val ww = full.w; val wh = full.h
        val seen = BooleanArray(ww * wh)
        for (start in seen.indices) {
            if (seen[start] || full.ink[start]) continue
            var border = false; var other = false
            var minX = Int.MAX_VALUE; var maxX = Int.MIN_VALUE; var minY = Int.MAX_VALUE; var maxY = Int.MIN_VALUE
            val queue = ArrayDeque<Int>()
            queue.add(start); seen[start] = true
            while (queue.isNotEmpty()) {
                val q = queue.removeFirst()
                val cx = q % ww; val cy = q / ww
                if (cx == 0 || cy == 0 || cx == ww - 1 || cy == wh - 1) border = true
                if (full.otherLine[q]) other = true
                minX = minOf(minX, cx); maxX = maxOf(maxX, cx); minY = minOf(minY, cy); maxY = maxOf(maxY, cy)
                for ((dx, dy) in NEIGHBORS4) {
                    val nx = cx + dx; val ny = cy + dy
                    if (nx < 0 || ny < 0 || nx >= ww || ny >= wh) continue
                    val nk = ny * ww + nx
                    if (seen[nk] || full.ink[nk]) continue
                    seen[nk] = true
                    queue.add(nk)
                }
            }
            if (border || other) continue
            val top = full.t + minY; val bottom = full.t + maxY + 1
            val left = full.l + minX; val right = full.l + maxX + 1
            if (bottom - top < min || right - left < min) continue
            if (top < b.top - band || bottom > b.bottom + band) continue
            if (mx in left until right && my in top until bottom) return true
        }
        return false
    }

    private val NEIGHBORS4 = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    fun analyze(gray: IntArray, width: Int, height: Int, words: List<Box>, i: Int, h: Int): Row? {
        val k = Knobs()
        val p = k.p
        val win = window(gray, width, height, words, i, h, k) ?: return null
        val b = words[i]
        val raw = topRun(win, win.raw, b, h, p)
        val er = topRun(win, win.ink, b, h, p)
        val sx0 = b.left + (b.width * (1 - p.sideSpan) / 2).toInt()
        val sx1 = b.right - (b.width * (1 - p.sideSpan) / 2).toInt()
        val bw = b.width.toDouble()
        return Row(
            rawRunH = raw.first.toDouble() / h,
            erasedRunH = er.first.toDouble() / h,
            runOverWord = er.first / bw,
            runFrom = (er.second - b.left) / bw,
            runTo = (er.third - b.left) / bw,
            centerHit = er.first > 0 && er.second < sx1 && er.third > sx0,
            base = probeWith(gray, width, height, words, i, h, k),
            relaxed = RELAX.associate { (name, kk) -> name to probeWith(gray, width, height, words, i, h, kk) },
        ).let { row ->
            val full = window(gray, width, height, words, i, h, k.copy(eraseOwn = false)) ?: return row
            val col = longestColumn(full, b, h, p)
            row.copy(
                boxHH = b.height.toDouble() / h,
                pillarCount = pillars(full, b, h).size,
                colRunH = col.first.toDouble() / h,
                colAboveH = (b.top - col.second).toDouble() / h,
                colBelowH = (col.third - b.bottom).toDouble() / h,
                cand = CANDIDATES.filter { it.first in CAND_DIAG }.associate { (n, kk) -> n to probeWith(gray, width, height, words, i, h, kk) },
            )
        }
    }
}
