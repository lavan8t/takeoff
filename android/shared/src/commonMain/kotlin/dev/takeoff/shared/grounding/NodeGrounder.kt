package dev.takeoff.shared.grounding

import dev.takeoff.shared.tree.UiNode
import dev.takeoff.shared.tree.UiTreeSnapshot
import kotlin.math.sqrt

data class ScoredNode(
    val node: UiNode,
    val score: Float,
)

sealed interface GroundingResult {
    data class Confident(val target: ScoredNode, val margin: Float) : GroundingResult
    data class Ambiguous(val candidates: List<ScoredNode>) : GroundingResult
    data object NoMatch : GroundingResult
}

object NodeGrounder {
    private const val CONFIDENT_SCORE = 0.45f
    private const val CONFIDENT_MARGIN = 0.15f

    fun ground(query: String, snapshot: UiTreeSnapshot): GroundingResult {
        val queryVec = tokenize(query)
        if (queryVec.isEmpty()) return GroundingResult.NoMatch

        val actionable = snapshot.topActionableNodes(limit = 40)
        if (actionable.isEmpty()) return GroundingResult.NoMatch

        val scored = actionable.map { node ->
            val nodeText = "${node.label} ${node.viewId.substringAfterLast('/')}"
            val score = cosineSimilarity(queryVec, tokenize(nodeText))
            ScoredNode(node, score)
        }.sortedByDescending { it.score }

        val top = scored.first()
        if (top.score <= 0f) return GroundingResult.NoMatch

        val secondScore = scored.getOrNull(1)?.score ?: 0f
        val margin = top.score - secondScore

        return if (top.score >= CONFIDENT_SCORE && margin >= CONFIDENT_MARGIN) {
            GroundingResult.Confident(top, margin)
        } else {
            GroundingResult.Ambiguous(scored.take(3))
        }
    }

    private fun tokenize(text: String): Map<String, Float> {
        val tokens = text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyMap()
        val counts = mutableMapOf<String, Float>()
        for (t in tokens) {
            counts[t] = (counts[t] ?: 0f) + 1f
        }
        return counts
    }

    private fun cosineSimilarity(a: Map<String, Float>, b: Map<String, Float>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for ((k, v) in a) {
            normA += v * v
            val bv = b[k] ?: 0f
            dot += v * bv
        }
        for (v in b.values) {
            normB += v * v
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0f) 0f else dot / denom
    }
}
