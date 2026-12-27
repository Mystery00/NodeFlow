package app.mystery0.nodeflow.core.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PaddingValuesExtensionsTest {
    private val scaffold = PaddingValues(start = 16.dp, top = 64.dp, end = 24.dp, bottom = 32.dp)
    private val cutout = WindowInsets(left = 120, right = 20).asPaddingValues(Density(2f))

    @Test
    fun ltrUsesLargerInsetPerSideAndKeepsVerticalPadding() {
        val direction = LayoutDirection.Ltr
        val result = scaffold.mergeHorizontalInsets(cutout, direction)
        assertThat(result.calculateStartPadding(direction)).isEqualTo(60.dp)
        assertThat(result.calculateEndPadding(direction)).isEqualTo(24.dp)
        assertThat(result.calculateTopPadding()).isEqualTo(64.dp)
        assertThat(result.calculateBottomPadding()).isEqualTo(32.dp)
    }

    @Test
    fun rtlMapsPhysicalLeftCutoutToEndAndAllowsSeparateFabClearance() {
        val direction = LayoutDirection.Rtl
        val result = scaffold.mergeHorizontalInsets(cutout, direction, top = 0.dp, bottom = 112.dp)
        assertThat(result.calculateStartPadding(direction)).isEqualTo(16.dp)
        assertThat(result.calculateEndPadding(direction)).isEqualTo(60.dp)
        assertThat(result.calculateTopPadding()).isEqualTo(0.dp)
        assertThat(result.calculateBottomPadding()).isEqualTo(112.dp)
    }

    @Test
    fun scaffoldAlreadyIncludesCutout() {
        val result = PaddingValues(start = 60.dp).mergeHorizontalInsets(cutout, LayoutDirection.Ltr)
        assertThat(result.calculateLeftPadding(LayoutDirection.Ltr)).isEqualTo(60.dp)
        assertThat(result.calculateRightPadding(LayoutDirection.Ltr)).isEqualTo(10.dp)
    }
}
