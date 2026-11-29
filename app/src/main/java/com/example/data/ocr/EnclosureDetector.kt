package com.example.data.ocr

import com.example.data.ocr.UnderlineDetector.Box

/**
 * 네모 · 동그라미로 두른 어절 찾기(4번째 빌드 ① · 설계 = docs/design/FOURTH-BUILD-2026-11.md). 순수 Kotlin — JVM에서 테스트한다.
 * **아직 앱 경로에 잇지 않았다**(화면 연결은 설계 승인 뒤). [UnderlinePreselect]는 이 파일을 부르지 않는다.
 *
 * 규칙: 어절 상자 b(줄 높이 H) 둘레에서, **모든 어절 상자 안쪽을 지운 잉크**(글자 획을 빼고 펜 표시만 남기려고)가 8방향으로 이어져
 * b의 위 · 아래 · 왼쪽 · 오른쪽 네 띠 모두에 닿고, 그 덩어리가 b 둘레 창(가로 ±[Params.windowXRatio]H · 세로 ±[Params.windowYRatio]H)의
 * 가장자리에 닿지 않으면(여러 줄을 두른 글상자 · 표 · 그림 테두리를 빼려고) 「두른 표시」로 본다.
 * - 위 · 아래 띠 = b 가로 가운데 [Params.sideSpan] 몫의 열 × 상자 밖 [Params.bandRatio]H 행.
 * - 왼 · 오른 띠 = b 세로 가운데 [Params.sideSpan] 몫의 행에서 상자 왼쪽 · 오른쪽 밖 어디든 — 여러 어절을 한 번에 두른 표시.
 * 밑줄만 있으면 아래 띠만, 윗줄 밑줄은 위 띠만 닿는다 — 둘을 잇는 세로 획(네모 · 동그라미의 옆변)이 있어야 네 띠가 한 덩어리가 된다.
 * 상자 안쪽을 지우는 까닭: 지우지 않으면 글자 획이 윗줄 밑줄 · 이 줄 밑줄 · 이웃 어절을 이어 네 띠를 채울 수 있다.
 * 안쪽 가장자리 [Params.edgeRatio]H는 지우지 않는다 — 둘레가 상자 모서리를 스치며 지나갈 때 끊기지 않게.
 *
 * 한계: 둘레가 밑줄 · 윗줄 밑줄과 이어지면(펜을 떼지 않고 그음) 덩어리가 창 가장자리까지 번져 버려진다 — 그 어절은 밑줄 쪽 규칙이 켠다.
 * 둘레가 끊긴(펜을 덜 닫은) 표시는 두른 것으로 보지 않는다. 잉크 판정은 그 창의 종이(75백분위)와 어절 글자(2백분위)의 차에 대한 비율이다.
 */
object EnclosureDetector {

    data class Params(
        /** 어두움 = (종이 − 값) ≥ 이 비율 × (종이 − 글자 2백분위). */
        val darkRatio: Double = 0.35,
        /** 종이 − 글자가 이보다 작으면(0..255) 그 어절은 건너뛴다(빈 상자 · 잡티). */
        val minDelta: Int = 40,
        /** 위 · 아래 · 옆 띠 깊이(× H, 상자 밖). */
        val bandRatio: Double = 0.8,
        /** 상자 안쪽 가장자리 중 지우지 않는 폭(× H). */
        val edgeRatio: Double = 0.12,
        /** 위 · 아래 띠는 어절 가로 가운데 이 몫, 옆 띠는 세로 가운데 이 몫만 본다(모서리는 띠에 넣지 않는다). */
        val sideSpan: Double = 0.5,
        /** 덩어리를 따라가는 창: 상자에서 가로 ± 이 값 × H(여러 어절을 한 번에 두른 표시까지). 창 가장자리에 닿은 덩어리는 버린다. */
        val windowXRatio: Double = 8.0,
        /** 창: 상자에서 세로 ± 이 값 × H(1H 넘게 위아래로 번진 덩어리 = 여러 줄 틀). */
        val windowYRatio: Double = 1.0,
        /** 윗줄 · 아랫줄 어절 상자는 위아래로 이만큼(× H) 더 줄여 지운다(상자 여백에 든 둘레 변을 살리려고). */
        val otherLineShrinkRatio: Double = 0.3
    )

    /**
     * [words]의 어절마다 두른 표시 안인지. [lineHeight]는 어절마다 그 줄 높이 H(px) — 같은 길이.
     * [gray]는 0..255 회색조, 행 우선([width]×[height]). 상자는 같은 비트맵 좌표.
     */
    fun enclosed(gray: IntArray, width: Int, height: Int, words: List<Box>, lineHeight: List<Int>, params: Params = Params()): BooleanArray {
        require(gray.size == width * height) { "gray size" }
        require(words.size == lineHeight.size) { "lineHeight size" }
        return BooleanArray(words.size) { i -> probe(gray, width, height, words, i, lineHeight[i], params) == Probe.ENCLOSED }
    }

    /** 어절 하나의 판정과 떨어진 까닭(측정 · 진단용 — 좌표 · 글 없음). */
    enum class Probe { ENCLOSED, NO_CONTRAST, NO_BOTTOM, NO_TOP, NO_SIDES, TOO_BIG }

    /** 어절 하나 둘레 창의 잉크 판정(펜 표시 후보 · 어절 안쪽은 지움). 창 좌상단 ([left], [top]) · 크기 [w]×[h] · 행 우선. 진단 그림에도 쓴다. */
    class InkWindow(val left: Int, val top: Int, val w: Int, val h: Int, val ink: BooleanArray, val erased: BooleanArray)

    /** [probe]가 보는 창. 대비가 모자라거나 창이 없으면 null. */
    fun inkWindow(gray: IntArray, width: Int, height: Int, words: List<Box>, i: Int, h: Int, p: Params = Params()): InkWindow? {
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

        val windowVals = IntArray(ww * wh) { k -> gray[(t + k / ww) * width + l + k % ww] }
        val paper = windowVals.copyOf().also { it.sort() }[((windowVals.size - 1) * 0.75).toInt()]
        val inkVals = ArrayList<Int>()
        for (y in b.top.coerceIn(0, height) until b.bottom.coerceIn(0, height)) for (x in b.left.coerceIn(0, width) until b.right.coerceIn(0, width)) inkVals += gray[y * width + x]
        if (inkVals.isEmpty()) return null
        inkVals.sort()
        val delta = paper - inkVals[((inkVals.size - 1) * 0.02).toInt()]
        if (delta < p.minDelta) return null

        val edge = (p.edgeRatio * h).toInt()
        // 창 안에 걸친 어절 상자들의 «지울 안쪽»(가장자리 edge만큼 줄인 상자)
        // 같은 줄 어절(세로 가운데가 b 안)은 가장자리 edge만, 윗줄 · 아랫줄 어절은 위아래로 [Params.otherLineShrinkRatio]H씩 더 줄여 지운다 —
        // 엔진 상자는 글자보다 위아래로 넉넉해서, 줄 사이를 지나는 둘레 위 · 아래 변이 이웃 줄 상자 안쪽에 들어 지워지지 않게.
        val other = (p.otherLineShrinkRatio * h).toInt()
        val holes = words.filter { it.right > l && it.left < r && it.bottom > t && it.top < bt }
            .map {
                val cy = (it.top + it.bottom) / 2
                val v = if (cy in b.top until b.bottom) edge else maxOf(edge, other)
                Box(it.left + edge, it.top + v, it.right - edge, it.bottom - v)
            }
            .filter { it.width > 0 && it.height > 0 }
        val ink = BooleanArray(ww * wh)
        val erased = BooleanArray(ww * wh)
        for (k in ink.indices) {
            val x = l + k % ww
            val y = t + k / ww
            if (holes.any { x >= it.left && x < it.right && y >= it.top && y < it.bottom }) { erased[k] = true; continue }
            ink[k] = (paper - windowVals[k]).toDouble() / delta >= p.darkRatio
        }
        return InkWindow(l, t, ww, wh, ink, erased)
    }

    fun probe(gray: IntArray, width: Int, height: Int, words: List<Box>, i: Int, h: Int, p: Params = Params()): Probe {
        val b = words[i]
        val win = inkWindow(gray, width, height, words, i, h, p) ?: return Probe.NO_CONTRAST
        val l = win.left
        val t = win.top
        val ww = win.w
        val wh = win.h
        val ink = win.ink

        val band = (p.bandRatio * h).toInt().coerceAtLeast(1)
        val sx0 = b.left + (b.width * (1 - p.sideSpan) / 2).toInt()
        val sx1 = b.right - (b.width * (1 - p.sideSpan) / 2).toInt()
        val sy0 = b.top + (b.height * (1 - p.sideSpan) / 2).toInt()
        val sy1 = b.bottom - (b.height * (1 - p.sideSpan) / 2).toInt()
        // 띠는 상자 **밖**만 센다 — 가장자리 안쪽은 이어짐에만 쓴다(어절 자기 글자 윗획 · 양 끝 세로획이 밑줄과 이어져 네 띠를 채우지 않게).
        fun inTop(x: Int, y: Int) = x in sx0 until sx1 && y >= b.top - band && y < b.top
        fun inBottom(x: Int, y: Int) = x in sx0 until sx1 && y >= b.bottom && y < b.bottom + band
        // 옆 띠: 어절 세로 가운데 행에서 상자 왼쪽(오른쪽) 어디든 — 여러 어절을 한 번에 두른 표시는 옆변이 이웃 어절 너머에 있다.
        fun inLeft(x: Int, y: Int) = y in sy0 until sy1 && x < b.left
        fun inRight(x: Int, y: Int) = y in sy0 until sy1 && x >= b.right

        val seen = BooleanArray(ink.size)
        var best = Probe.NO_BOTTOM
        for (start in ink.indices) {
            if (!ink[start] || seen[start] || !inBottom(l + start % ww, t + start / ww)) continue
            var top = false; var left = false; var right = false; var border = false
            val queue = ArrayDeque<Int>()
            queue.add(start); seen[start] = true
            while (queue.isNotEmpty()) {
                val k = queue.removeFirst()
                val cx = k % ww
                val cy = k / ww
                val x = l + cx
                val y = t + cy
                if (inTop(x, y)) top = true
                if (inLeft(x, y)) left = true
                if (inRight(x, y)) right = true
                if (cx == 0 || cy == 0 || cx == ww - 1 || cy == wh - 1) border = true
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = cx + dx
                    val ny = cy + dy
                    if (nx < 0 || ny < 0 || nx >= ww || ny >= wh) continue
                    val nk = ny * ww + nx
                    if (seen[nk] || !ink[nk]) continue
                    seen[nk] = true
                    queue.add(nk)
                }
            }
            val why = when {
                !top -> Probe.NO_TOP
                !(left && right) -> Probe.NO_SIDES
                border -> Probe.TOO_BIG
                else -> return Probe.ENCLOSED
            }
            if (why.ordinal > best.ordinal) best = why
        }
        return best
    }
}
