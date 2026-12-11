package com.example.core.dsp

import kotlin.math.max
import kotlin.math.min

/**
 * Manual edit overrides implementing D13:
 * finalCuts = (autoCuts - keepRanges) ∪ deleteRanges
 * keepRanges and deleteRanges never overlap: the newest edit clips overlapping regions from the opposite set.
 */
data class EditModel(
    val keepRanges: List<FrameRange> = emptyList(),
    val deleteRanges: List<FrameRange> = emptyList()
) {
    fun addKeep(range: FrameRange, totalFrames: Long): EditModel {
        val clamped = clampRange(range, totalFrames) ?: return this
        val updatedDeletes = subtractRanges(deleteRanges, listOf(clamped))
        val updatedKeeps = mergeRanges(keepRanges + clamped)
        return EditModel(keepRanges = updatedKeeps, deleteRanges = updatedDeletes)
    }

    fun addDelete(range: FrameRange, totalFrames: Long): EditModel {
        val clamped = clampRange(range, totalFrames) ?: return this
        val updatedKeeps = subtractRanges(keepRanges, listOf(clamped))
        val updatedDeletes = mergeRanges(deleteRanges + clamped)
        return EditModel(keepRanges = updatedKeeps, deleteRanges = updatedDeletes)
    }

    fun clearRange(range: FrameRange, totalFrames: Long): EditModel {
        val clamped = clampRange(range, totalFrames) ?: return this
        return EditModel(
            keepRanges = subtractRanges(keepRanges, listOf(clamped)),
            deleteRanges = subtractRanges(deleteRanges, listOf(clamped))
        )
    }

    companion object {
        fun clampRange(range: FrameRange, totalFrames: Long): FrameRange? {
            val s = range.start.coerceIn(0L, totalFrames)
            val e = range.end.coerceIn(0L, totalFrames)
            return if (e > s) FrameRange(s, e) else null
        }

        fun mergeRanges(ranges: List<FrameRange>): List<FrameRange> {
            val valid = ranges.filter { !it.isEmpty }.sorted()
            if (valid.isEmpty()) return emptyList()
            val merged = ArrayList<FrameRange>(valid.size)
            var current = valid[0]
            for (i in 1 until valid.size) {
                val next = valid[i]
                if (current.overlapsOrTouches(next)) {
                    current = FrameRange(current.start, max(current.end, next.end))
                } else {
                    merged.add(current)
                    current = next
                }
            }
            merged.add(current)
            return merged
        }

        fun subtractRanges(
            source: List<FrameRange>,
            toRemove: List<FrameRange>
        ): List<FrameRange> {
            val src = mergeRanges(source)
            val rem = mergeRanges(toRemove)
            if (src.isEmpty() || rem.isEmpty()) return src

            val result = ArrayList<FrameRange>()
            var rIdx = 0
            for (s in src) {
                var cursor = s.start
                while (rIdx < rem.size && rem[rIdx].end <= s.start) {
                    rIdx++
                }
                var j = rIdx
                while (j < rem.size && rem[j].start < s.end) {
                    val r = rem[j]
                    if (r.start > cursor) {
                        result.add(FrameRange(cursor, min(r.start, s.end)))
                    }
                    cursor = max(cursor, r.end)
                    if (cursor >= s.end) break
                    j++
                }
                if (cursor < s.end) {
                    result.add(FrameRange(cursor, s.end))
                }
            }
            return result
        }
    }
}

data class EditHistory(
    val current: EditModel = EditModel(),
    val undoStack: List<EditModel> = emptyList(),
    val redoStack: List<EditModel> = emptyList()
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun apply(next: EditModel): EditHistory {
        if (next == current) return this
        val nextUndo = (undoStack + current).takeLast(50)
        return EditHistory(current = next, undoStack = nextUndo, redoStack = emptyList())
    }

    fun undo(): EditHistory {
        if (undoStack.isEmpty()) return this
        val previous = undoStack.last()
        return EditHistory(
            current = previous,
            undoStack = undoStack.dropLast(1),
            redoStack = redoStack + current
        )
    }

    fun redo(): EditHistory {
        if (redoStack.isEmpty()) return this
        val restored = redoStack.last()
        return EditHistory(
            current = restored,
            undoStack = undoStack + current,
            redoStack = redoStack.dropLast(1)
        )
    }
}

data class CutPlan(
    val totalFrames: Long,
    val autoCuts: List<FrameRange>,
    val finalCuts: List<FrameRange>,
    val keptRanges: List<FrameRange>
) {
    val removedFrames: Long = finalCuts.sumOf { it.length }
    val keptFrames: Long = keptRanges.sumOf { it.length }
    val isNothingToExport: Boolean get() = keptFrames <= 0L
}

object CutPlanner {

    fun buildPlan(
        totalFrames: Long,
        autoCuts: List<FrameRange>,
        editModel: EditModel
    ): CutPlan {
        if (totalFrames <= 0L) {
            return CutPlan(0L, emptyList(), emptyList(), emptyList())
        }
        val normalizedAuto = EditModel.mergeRanges(
            autoCuts.mapNotNull { EditModel.clampRange(it, totalFrames) }
        )
        val afterKeep = EditModel.subtractRanges(normalizedAuto, editModel.keepRanges)
        val finalCuts = EditModel.mergeRanges(
            afterKeep + editModel.deleteRanges.mapNotNull { EditModel.clampRange(it, totalFrames) }
        )
        val keptRanges = complement(finalCuts, totalFrames)
        return CutPlan(
            totalFrames = totalFrames,
            autoCuts = normalizedAuto,
            finalCuts = finalCuts,
            keptRanges = keptRanges
        )
    }

    fun complement(cuts: List<FrameRange>, totalFrames: Long): List<FrameRange> {
        if (totalFrames <= 0L) return emptyList()
        val mergedCuts = EditModel.mergeRanges(cuts.mapNotNull { EditModel.clampRange(it, totalFrames) })
        val kept = ArrayList<FrameRange>()
        var cursor = 0L
        for (cut in mergedCuts) {
            if (cut.start > cursor) {
                kept.add(FrameRange(cursor, cut.start))
            }
            cursor = max(cursor, cut.end)
        }
        if (cursor < totalFrames) {
            kept.add(FrameRange(cursor, totalFrames))
        }
        return kept
    }

    /** Section 7 / P6: Exact coordinate conversion between pixel x and frame index. */
    fun pixelToFrame(
        x: Float,
        firstVisibleFrame: Long,
        framesPerPixel: Double,
        totalFrames: Long
    ): Long {
        if (totalFrames <= 0L || framesPerPixel <= 0.0) return 0L
        val raw = firstVisibleFrame + (x.toDouble() * framesPerPixel).toLong()
        return raw.coerceIn(0L, totalFrames)
    }

    fun frameToPixel(
        frame: Long,
        firstVisibleFrame: Long,
        framesPerPixel: Double
    ): Float {
        if (framesPerPixel <= 0.0) return 0f
        return ((frame - firstVisibleFrame).toDouble() / framesPerPixel).toFloat()
    }
}
