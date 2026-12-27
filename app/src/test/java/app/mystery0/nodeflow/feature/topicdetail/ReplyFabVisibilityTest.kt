package app.mystery0.nodeflow.feature.topicdetail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReplyFabVisibilityTest {
    private val fab = ReplyFabVisibility(touchSlop = 10f)

    private fun scroll(y: Float, source: NestedScrollSource = NestedScrollSource.UserInput) {
        assertThat(fab.onPostScroll(Offset(0f, y), Offset.Zero, source)).isEqualTo(Offset.Zero)
    }

    @Test
    fun onlySustainedUserScrollChangesVisibility() {
        scroll(-6f)
        scroll(2f)
        scroll(-6f)
        assertThat(fab.visible).isTrue()
        scroll(-4f)
        assertThat(fab.visible).isFalse()
        scroll(5f)
        assertThat(fab.visible).isFalse()
        scroll(6f)
        assertThat(fab.visible).isTrue()
    }

    @Test
    fun programmaticScrollDoesNotHideAndJumpClearsPendingDistance() {
        scroll(-1000f, NestedScrollSource.SideEffect)
        assertThat(fab.visible).isTrue()
        scroll(-12f)
        assertThat(fab.visible).isFalse()
        scroll(-8f)
        fab.show()
        scroll(-3f)
        assertThat(fab.visible).isTrue()
    }
}
