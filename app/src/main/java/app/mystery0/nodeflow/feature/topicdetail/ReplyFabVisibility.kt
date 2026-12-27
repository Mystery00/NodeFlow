package app.mystery0.nodeflow.feature.topicdetail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

internal class ReplyFabVisibility(private val touchSlop: Float) : NestedScrollConnection {
    var visible by mutableStateOf(true)
        private set
    private var distance = 0f

    fun show() {
        visible = true
        distance = 0f
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // 只累计列表实际消费的手势距离，忽略惯性、程序定位和内容高度变化。
        if (source != NestedScrollSource.UserInput || consumed.y == 0f) return Offset.Zero
        if (distance * consumed.y < 0f) distance = 0f
        distance += consumed.y
        if (distance <= -touchSlop) {
            visible = false
            distance = 0f
        } else if (distance >= touchSlop) {
            show()
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        distance = 0f
        return Velocity.Zero
    }
}
