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
    )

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
    )

    private class Win(val l: Int, val t: Int, val w: Int, val h: Int, val raw: BooleanArray, val ink: BooleanArray)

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
                val v = if (cy in b.top until b.bottom) edge else maxOf(edge, other)
                Box(it.left + edge, it.top + v, it.right - edge, it.bottom - v)
            }
            .filter { it.width > 0 && it.height > 0 }
        val raw = BooleanArray(ww * wh) { q -> (paper - vals[q]).toDouble() / delta >= p.darkRatio }
        val ink = BooleanArray(ww * wh) { q ->
            val x = l + q % ww
            val y = t + q / ww
            raw[q] && holes.none { x >= it.left && x < it.right && y >= it.top && y < it.bottom }
        }
        return Win(l, t, ww, wh, raw, ink)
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
        val l = win.l; val t = win.t; val ww = win.w; val wh = win.h; val ink = win.ink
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
            val queue = ArrayDeque<Int>()
            queue.add(start); seen[start] = true
            while (queue.isNotEmpty()) {
                val q = queue.removeFirst()
                val cx = q % ww; val cy = q / ww
                val x = l + cx; val y = t + cy
                if (inTop(x, y)) top = true
                if (inLeft(x, y)) left = true
                if (inRight(x, y)) right = true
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
            val why = when {
                !top -> EnclosureDetector.Probe.NO_TOP
                !(left && right) -> EnclosureDetector.Probe.NO_SIDES
                border && !k.ignoreBorder -> EnclosureDetector.Probe.TOO_BIG
                else -> return EnclosureDetector.Probe.ENCLOSED
            }
            if (why.ordinal > best.ordinal) best = why
        }
        return best
    }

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
        )
    }
}
