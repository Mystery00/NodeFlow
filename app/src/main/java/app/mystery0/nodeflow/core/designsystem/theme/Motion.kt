package app.mystery0.nodeflow.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing

object NodeFlowMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val PAGE_ENTER_DURATION_MS = 350
    const val PAGE_POP_DURATION_MS = 300
    const val TAB_ENTER_DURATION_MS = 150
    const val TAB_EXIT_DURATION_MS = 100
    const val STATE_CROSSFADE_DURATION_MS = 200
    const val IMAGE_CROSSFADE_DURATION_MS = 200
    const val APP_BAR_EXPAND_DURATION_MS = 300
    const val MICRO_DURATION_MS = 150
}
