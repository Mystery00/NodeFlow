package app.mystery0.nodeflow.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NodeNavigationTest {
    @Test
    fun onlySameNodeOnNodeRouteIsSuppressed() {
        val route = NodeFlowDestinations.NodeRoute
        assertThat(isCurrentNode(route, " Create ", "create ")).isTrue()
        assertThat(isCurrentNode(route, "create", "creator")).isFalse()
        assertThat(isCurrentNode(NodeFlowDestinations.TopicRoute, "create", "create")).isFalse()
        assertThat(isCurrentNode(route, null, "create")).isFalse()
        assertThat(isCurrentNode(null, null, "create")).isFalse()
    }
}
