package com.phoneuse.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The 3 ARTEMIS autonomous execution phases. */
enum class ArtemisPhase { PLANNER, OPERATOR, CHECKER }

/**
 * 3-layer screen understanding stack:
 * 1. Accessibility tree (fastest, exact semantic nodes)
 * 2. OCR fallback (when nodes are missing on custom views / games / canvas)
 * 3. Vision fallback (full screenshot multimodal reasoning)
 */
enum class ScreenLayer(val label: String) {
    ACCESSIBILITY("Accessibility"),
    OCR("OCR Fallback"),
    VISION("Vision Fallback"),
}

data class ArtemisStep(
    val index: Int,
    val phase: ArtemisPhase,
    val action: String,
    val layer: ScreenLayer,
    val verified: Boolean,
    val durationMs: Long,
    val note: String = "",
)

data class ArtemisReplay(
    val task: String,
    val steps: List<ArtemisStep>,
    val succeeded: Boolean,
    val totalDurationMs: Long,
) {
    val layersUsed: Set<ScreenLayer> get() = steps.mapTo(linkedSetOf()) { it.layer }
    val summary: String
        get() = buildString {
            append(if (succeeded) "Completed" else "Needs review")
            append(" in ${steps.size} step")
            if (steps.size != 1) append("s")
            append(" (${totalDurationMs}ms) · Layers: ")
            append(layersUsed.joinToString(", ") { it.label })
        }
}

/**
 * Google ARTEMIS-style Planner -> Operator -> Checker loop controller with 3-layer
 * screen understanding fallback selection and live Execution Replay tracking.
 */
object ArtemisLoop {
    private val _lastReplay = MutableStateFlow<ArtemisReplay?>(null)
    val lastReplay: StateFlow<ArtemisReplay?> = _lastReplay.asStateFlow()

    /**
     * Selects the best screen understanding layer available right now:
     * Accessibility first, then OCR, then Vision multimodal fallback.
     */
    fun selectScreenLayer(
        hasAccessibilityNodes: Boolean,
        hasOcrText: Boolean,
    ): ScreenLayer = when {
        hasAccessibilityNodes -> ScreenLayer.ACCESSIBILITY
        hasOcrText -> ScreenLayer.OCR
        else -> ScreenLayer.VISION
    }

    /**
     * Runs a structured Planner -> Operator -> Checker loop over a list of [plannedActions],
     * recording every phase transition and verification result into an [ArtemisReplay].
     */
    suspend fun execute(
        task: String,
        plannedActions: List<String>,
        observeLayer: suspend () -> ScreenLayer = { ScreenLayer.ACCESSIBILITY },
        operate: suspend (action: String, layer: ScreenLayer) -> Boolean,
        check: suspend (action: String, layer: ScreenLayer) -> Boolean = { _, _ -> true },
    ): ArtemisReplay {
        val startedAt = System.currentTimeMillis()
        val steps = mutableListOf<ArtemisStep>()
        var allOk = true

        // 1. Planner phase
        val planLayer = observeLayer()
        steps += ArtemisStep(
            index = steps.size + 1,
            phase = ArtemisPhase.PLANNER,
            action = "Planned ${plannedActions.size} step(s) for \"$task\"",
            layer = planLayer,
            verified = plannedActions.isNotEmpty(),
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        )

        // 2. Operator -> 3. Checker phases for each step
        for (action in plannedActions) {
            val opStart = System.currentTimeMillis()
            val layer = observeLayer()
            val opOk = operate(action, layer)
            steps += ArtemisStep(
                index = steps.size + 1,
                phase = ArtemisPhase.OPERATOR,
                action = action,
                layer = layer,
                verified = opOk,
                durationMs = (System.currentTimeMillis() - opStart).coerceAtLeast(1L),
            )

            val checkStart = System.currentTimeMillis()
            val verified = opOk && check(action, layer)
            steps += ArtemisStep(
                index = steps.size + 1,
                phase = ArtemisPhase.CHECKER,
                action = if (verified) "Verified: $action" else "Verification failed: $action",
                layer = layer,
                verified = verified,
                durationMs = (System.currentTimeMillis() - checkStart).coerceAtLeast(1L),
            )
            if (!verified) {
                allOk = false
                break
            }
        }

        val replay = ArtemisReplay(
            task = task,
            steps = steps,
            succeeded = allOk,
            totalDurationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        )
        _lastReplay.value = replay
        return replay
    }

    fun clearReplay() {
        _lastReplay.value = null
    }
}
