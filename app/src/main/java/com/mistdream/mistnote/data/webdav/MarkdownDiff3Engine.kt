package com.mistdream.mistnote.data.webdav

enum class HunkChoice {
    KEEP_LOCAL,
    KEEP_REMOTE,
    KEEP_BOTH
}

sealed interface MergeSegment {
    data class Clean(val lines: List<String>) : MergeSegment
    data class Conflict(
        val id: Int,
        val baseLines: List<String>,
        val localLines: List<String>,
        val remoteLines: List<String>
    ) : MergeSegment
}

data class Merge3Result(
    val segments: List<MergeSegment>,
    val conflictCount: Int
) {
    val hasConflicts: Boolean
        get() = conflictCount > 0

    val mergedCleanText: String?
        get() = if (hasConflicts) {
            null
        } else {
            segments.filterIsInstance<MergeSegment.Clean>()
                .flatMap { it.lines }
                .joinToString("\n")
        }
}

internal data class DiffHunk(
    val baseStart: Int,
    val baseEnd: Int,
    val replacement: List<String>
)

private enum class EditOpKind {
    KEEP,
    DELETE,
    INSERT
}

private data class EditOp(
    val kind: EditOpKind,
    val baseIndex: Int,
    val targetLine: String = ""
)

object MarkdownDiff3Engine {

    fun normalizeLineEndings(text: String): String =
        text.replace("\r\n", "\n").replace('\r', '\n')

    fun splitNormalizedLines(text: String): List<String> {
        val norm = normalizeLineEndings(text)
        return if (norm.isEmpty()) emptyList() else norm.split('\n')
    }

    /**
     * Line-level Myers shortest-edit-script diff from [base] to [target].
     */
    internal fun computeDiffHunks(base: List<String>, target: List<String>): List<DiffHunk> {
        if (base == target) return emptyList()

        // Trim common prefix and suffix to keep typical paragraph edits O(1) in diff size
        var prefix = 0
        val minSize = minOf(base.size, target.size)
        while (prefix < minSize && base[prefix] == target[prefix]) {
            prefix++
        }
        var suffix = 0
        while (
            suffix < (base.size - prefix) &&
            suffix < (target.size - prefix) &&
            base[base.size - 1 - suffix] == target[target.size - 1 - suffix]
        ) {
            suffix++
        }

        val midBase = base.subList(prefix, base.size - suffix)
        val midTarget = target.subList(prefix, target.size - suffix)

        if (midBase.isEmpty() && midTarget.isEmpty()) return emptyList()
        if (midBase.isEmpty()) {
            return listOf(DiffHunk(prefix, prefix, midTarget.toList()))
        }
        if (midTarget.isEmpty()) {
            return listOf(DiffHunk(prefix, prefix + midBase.size, emptyList()))
        }

        val ops = myersEditScript(midBase, midTarget)
        val hunks = mutableListOf<DiffHunk>()
        var i = 0
        while (i < ops.size) {
            if (ops[i].kind == EditOpKind.KEEP) {
                i++
                continue
            }
            var baseStart = Int.MAX_VALUE
            var baseEnd = Int.MIN_VALUE
            val replacement = mutableListOf<String>()
            while (i < ops.size && ops[i].kind != EditOpKind.KEEP) {
                val op = ops[i]
                when (op.kind) {
                    EditOpKind.DELETE -> {
                        val absIdx = prefix + op.baseIndex
                        if (absIdx < baseStart) baseStart = absIdx
                        if (absIdx + 1 > baseEnd) baseEnd = absIdx + 1
                    }
                    EditOpKind.INSERT -> {
                        val absIdx = prefix + op.baseIndex
                        if (absIdx < baseStart) baseStart = absIdx
                        if (absIdx > baseEnd) baseEnd = absIdx
                        replacement.add(op.targetLine)
                    }
                    EditOpKind.KEEP -> Unit
                }
                i++
            }
            if (baseStart != Int.MAX_VALUE) {
                hunks.add(DiffHunk(baseStart, maxOf(baseStart, baseEnd), replacement))
            }
        }
        return hunks
    }

    private fun myersEditScript(a: List<String>, b: List<String>): List<EditOp> {
        val n = a.size
        val m = b.size
        val maxD = n + m
        // Fallback guard for massive diffs to avoid huge memory allocation
        if (maxD > 8000) {
            return buildList {
                for (idx in 0 until n) add(EditOp(EditOpKind.DELETE, idx))
                for (line in b) add(EditOp(EditOpKind.INSERT, n, line))
            }
        }

        val offset = maxD
        var v = IntArray(2 * maxD + 1)
        val trace = ArrayList<IntArray>()

        outer@ for (d in 0..maxD) {
            trace.add(v.copyOf())
            for (k in -d..d step 2) {
                val kIdx = k + offset
                var x = if (k == -d || (k != d && v[kIdx - 1] < v[kIdx + 1])) {
                    v[kIdx + 1]
                } else {
                    v[kIdx - 1] + 1
                }
                var y = x - k
                while (x < n && y < m && a[x] == b[y]) {
                    x++
                    y++
                }
                v[kIdx] = x
                if (x >= n && y >= m) {
                    break@outer
                }
            }
        }

        val reversedOps = ArrayList<EditOp>(n + m)
        var x = n
        var y = m
        for (d in trace.lastIndex downTo 1) {
            val prevV = trace[d]
            val k = x - y
            val kIdx = k + offset
            val prevK = if (k == -d || (k != d && prevV[kIdx - 1] < prevV[kIdx + 1])) {
                k + 1
            } else {
                k - 1
            }
            val prevX = prevV[prevK + offset]
            val prevY = prevX - prevK

            while (x > prevX && y > prevY) {
                x--
                y--
                reversedOps.add(EditOp(EditOpKind.KEEP, x, a[x]))
            }
            if (x > prevX) {
                x--
                reversedOps.add(EditOp(EditOpKind.DELETE, x))
            } else if (y > prevY) {
                y--
                reversedOps.add(EditOp(EditOpKind.INSERT, prevX, b[y]))
            }
        }
        while (x > 0 && y > 0) {
            x--
            y--
            reversedOps.add(EditOp(EditOpKind.KEEP, x, a[x]))
        }
        reversedOps.reverse()
        return reversedOps
    }

    /**
     * Three-way merge between [base], [local], and [remote].
     * Non-overlapping edits merge cleanly; identical edits converge cleanly;
     * overlapping differing edits emit [MergeSegment.Conflict].
     */
    fun merge3(base: String, local: String, remote: String): Merge3Result {
        val baseLines = splitNormalizedLines(base)
        val localLines = splitNormalizedLines(local)
        val remoteLines = splitNormalizedLines(remote)

        if (localLines == remoteLines) {
            return Merge3Result(listOf(MergeSegment.Clean(localLines)), 0)
        }
        if (localLines == baseLines) {
            return Merge3Result(listOf(MergeSegment.Clean(remoteLines)), 0)
        }
        if (remoteLines == baseLines) {
            return Merge3Result(listOf(MergeSegment.Clean(localLines)), 0)
        }

        val localHunks = computeDiffHunks(baseLines, localLines)
        val remoteHunks = computeDiffHunks(baseLines, remoteLines)

        val rawSegments = mutableListOf<MergeSegment>()
        var basePos = 0
        var li = 0
        var ri = 0
        var nextConflictId = 1

        while (li < localHunks.size || ri < remoteHunks.size) {
            val lh = localHunks.getOrNull(li)
            val rh = remoteHunks.getOrNull(ri)
            val nextStart = minOf(lh?.baseStart ?: Int.MAX_VALUE, rh?.baseStart ?: Int.MAX_VALUE)

            if (nextStart > basePos) {
                rawSegments.add(MergeSegment.Clean(baseLines.subList(basePos, nextStart).toList()))
                basePos = nextStart
            }

            val lCluster = mutableListOf<DiffHunk>()
            val rCluster = mutableListOf<DiffHunk>()
            val clusterStart = basePos
            var clusterEnd = basePos

            // Seed cluster with all hunks starting exactly at clusterStart
            while (li < localHunks.size && localHunks[li].baseStart == clusterStart) {
                val h = localHunks[li++]
                lCluster.add(h)
                if (h.baseEnd > clusterEnd) clusterEnd = h.baseEnd
            }
            while (ri < remoteHunks.size && remoteHunks[ri].baseStart == clusterStart) {
                val h = remoteHunks[ri++]
                rCluster.add(h)
                if (h.baseEnd > clusterEnd) clusterEnd = h.baseEnd
            }

            // Expand cluster if any subsequent hunk strictly overlaps [clusterStart, clusterEnd)
            var expanded = true
            while (expanded) {
                expanded = false
                while (li < localHunks.size && localHunks[li].baseStart < clusterEnd) {
                    val h = localHunks[li++]
                    lCluster.add(h)
                    if (h.baseEnd > clusterEnd) clusterEnd = h.baseEnd
                    expanded = true
                }
                while (ri < remoteHunks.size && remoteHunks[ri].baseStart < clusterEnd) {
                    val h = remoteHunks[ri++]
                    rCluster.add(h)
                    if (h.baseEnd > clusterEnd) clusterEnd = h.baseEnd
                    expanded = true
                }
            }

            val localClusterLines = applyHunksToSlice(baseLines, clusterStart, clusterEnd, lCluster)
            val remoteClusterLines = applyHunksToSlice(baseLines, clusterStart, clusterEnd, rCluster)

            when {
                rCluster.isEmpty() -> rawSegments.add(MergeSegment.Clean(localClusterLines))
                lCluster.isEmpty() -> rawSegments.add(MergeSegment.Clean(remoteClusterLines))
                localClusterLines == remoteClusterLines -> rawSegments.add(MergeSegment.Clean(localClusterLines))
                else -> {
                    val baseClusterLines = baseLines.subList(clusterStart, clusterEnd).toList()
                    rawSegments.add(
                        MergeSegment.Conflict(
                            id = nextConflictId++,
                            baseLines = baseClusterLines,
                            localLines = localClusterLines,
                            remoteLines = remoteClusterLines
                        )
                    )
                }
            }
            basePos = clusterEnd
        }

        if (basePos < baseLines.size) {
            rawSegments.add(MergeSegment.Clean(baseLines.subList(basePos, baseLines.size).toList()))
        }

        val coalesced = coalesceCleanSegments(rawSegments)
        val conflictCount = coalesced.count { it is MergeSegment.Conflict }
        return Merge3Result(coalesced, conflictCount)
    }

    /**
     * Two-way diff turned into [Merge3Result] for external duplicate-import VCS comparison.
     */
    fun diff2AsConflictSegments(local: String, incoming: String): Merge3Result {
        val localLines = splitNormalizedLines(local)
        val incomingLines = splitNormalizedLines(incoming)
        if (localLines == incomingLines) {
            return Merge3Result(listOf(MergeSegment.Clean(localLines)), 0)
        }

        val hunks = computeDiffHunks(localLines, incomingLines)
        val rawSegments = mutableListOf<MergeSegment>()
        var pos = 0
        var nextConflictId = 1

        for (h in hunks) {
            if (h.baseStart > pos) {
                rawSegments.add(MergeSegment.Clean(localLines.subList(pos, h.baseStart).toList()))
            }
            val curSlice = localLines.subList(h.baseStart, h.baseEnd).toList()
            rawSegments.add(
                MergeSegment.Conflict(
                    id = nextConflictId++,
                    baseLines = emptyList(),
                    localLines = curSlice,
                    remoteLines = h.replacement
                )
            )
            pos = h.baseEnd
        }
        if (pos < localLines.size) {
            rawSegments.add(MergeSegment.Clean(localLines.subList(pos, localLines.size).toList()))
        }

        val coalesced = coalesceCleanSegments(rawSegments)
        val conflictCount = coalesced.count { it is MergeSegment.Conflict }
        return Merge3Result(coalesced, conflictCount)
    }

    fun resolveSegments(
        segments: List<MergeSegment>,
        choices: Map<Int, HunkChoice>
    ): String {
        val outLines = mutableListOf<String>()
        for (seg in segments) {
            when (seg) {
                is MergeSegment.Clean -> outLines.addAll(seg.lines)
                is MergeSegment.Conflict -> {
                    when (choices[seg.id] ?: HunkChoice.KEEP_LOCAL) {
                        HunkChoice.KEEP_LOCAL -> outLines.addAll(seg.localLines)
                        HunkChoice.KEEP_REMOTE -> outLines.addAll(seg.remoteLines)
                        HunkChoice.KEEP_BOTH -> {
                            outLines.addAll(seg.localLines)
                            outLines.addAll(seg.remoteLines)
                        }
                    }
                }
            }
        }
        return outLines.joinToString("\n")
    }

    private fun applyHunksToSlice(
        baseLines: List<String>,
        sliceStart: Int,
        sliceEnd: Int,
        hunks: List<DiffHunk>
    ): List<String> {
        if (hunks.isEmpty()) {
            return baseLines.subList(sliceStart, sliceEnd).toList()
        }
        val out = mutableListOf<String>()
        var cursor = sliceStart
        for (h in hunks) {
            if (h.baseStart > cursor) {
                out.addAll(baseLines.subList(cursor, h.baseStart))
            }
            out.addAll(h.replacement)
            cursor = h.baseEnd
        }
        if (cursor < sliceEnd) {
            out.addAll(baseLines.subList(cursor, sliceEnd))
        }
        return out
    }

    private fun coalesceCleanSegments(segments: List<MergeSegment>): List<MergeSegment> {
        if (segments.isEmpty()) return listOf(MergeSegment.Clean(emptyList()))
        val out = mutableListOf<MergeSegment>()
        for (seg in segments) {
            when (seg) {
                is MergeSegment.Clean -> {
                    val prev = out.lastOrNull()
                    if (prev is MergeSegment.Clean) {
                        out[out.lastIndex] = MergeSegment.Clean(prev.lines + seg.lines)
                    } else {
                        out.add(seg)
                    }
                }
                is MergeSegment.Conflict -> out.add(seg)
            }
        }
        return out
    }
}
