package app.mystery0.nodeflow.data.search

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.common.NodeFlowException
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchSortMode
import app.mystery0.nodeflow.core.model.SearchTopicHit
import app.mystery0.nodeflow.core.network.networkModule
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication

class Sov2exRemoteDataSourceTest {
    private val server = MockWebServer()
    private val app = koinApplication { modules(networkModule) }
    private val client = app.koin.get<OkHttpClient>(named("sov2exClient"))
    private lateinit var remote: Sov2exRemoteDataSource

    @Before
    fun setup() {
        server.start()
        remote = Sov2exRemoteDataSource(client, app.koin.get(), { it.toString() }, server.url("/").toString())
    }

    @After
    fun close() {
        server.shutdown()
        app.close()
    }

    @Test
    fun latestEncodesFiltersAndNeverReplaysCookiesOrCredentials() = runTest {
        server.enqueue(MockResponse().addHeader("Set-Cookie", "session=fixture; Path=/").setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))
        val query = SearchQuery("  C++ & 中文?# ", SearchSortMode.Latest, " android ", " alice+bob ")
        repeat(2) {
            remote.search(query, from = 40, size = 10)
            val request = server.takeRequest()
            assertThat(request.method).isEqualTo("GET")
            assertThat(request.getHeader("Accept")).isEqualTo("application/json")
            assertThat(request.getHeader("Cookie")).isNull()
            assertThat(request.getHeader("Authorization")).isNull()
            val url = requireNotNull(request.requestUrl)
            assertThat(url.encodedPath).isEqualTo("/api/search")
            assertThat(url.queryParameterNames.associateWith { url.queryParameter(it) }).containsExactly(
                "q", "C++ & 中文?#", "from", "40", "size", "10", "sort", "created",
                "order", "0", "node", "android", "username", "alice+bob",
            )
        }
        assertThat(client.cookieJar).isSameInstanceAs(CookieJar.NO_COOKIES)
    }

    @Test
    fun relevanceOmitsBlankFiltersAndParsesOptionalFieldsAndDates() = runTest {
        server.enqueue(MockResponse().setBody("""
            {"total":7,"hits":[
              {"_source":{"id":42,"title":"主题","content":"  正文\n  片段 ","member":"Alice",
                "replies":9,"created":"2026-01-01T00:00:00Z","ignored":true}},
              {"_id":"43","_source":{"title":"偏移","created":"2026-01-01T08:00:00+08:00"}},
              {"_source":{"id":44,"title":"本地","created":"2026-01-01T00:00:00"}},
              {"_source":{"id":45,"title":"未知","created":"invalid"}},
              {"_id":"bad","_source":{"title":"无编号"}},{"_source":null}
            ]}
        """.trimIndent()))
        val page = remote.search(SearchQuery("主题", node = " ", username = " "))
        val url = requireNotNull(server.takeRequest().requestUrl)
        assertThat(url.queryParameterNames.associateWith { url.queryParameter(it) }).containsExactly(
            "q", "主题", "from", "0", "size", "20", "sort", "sumup",
        )
        assertThat(page.total).isEqualTo(7)
        assertThat(page.items.map { it.topicId }).containsExactly(42L, 43L, 44L, 45L).inOrder()
        assertThat(page.items.first()).isEqualTo(SearchTopicHit(42, "主题", "正文 片段", "Alice", 9, 1767225600))
        assertThat(page.items[1]).isEqualTo(SearchTopicHit(43, "偏移", "", "", 0, 1767225600))
        assertThat(page.items[2].createdAtEpochSeconds).isEqualTo(1767225600L)
        assertThat(page.items[3].createdAtEpochSeconds).isNull()
        assertThat(page.hasMore).isTrue()
    }

    @Test
    fun pagingAdvancesOverInvalidHitsAndStopsAtTotal() = runTest {
        server.enqueue(MockResponse().setBody("""{"total":3,"hits":[{},{"_source":{"id":1,"title":"一"}}]}"""))
        server.enqueue(MockResponse().setBody("""{"total":3,"hits":[{"_source":{"id":2,"title":"二"}}]}"""))
        var count = 0
        val paging = Sov2exPagingSource(remote, SearchQuery("主题")) { count = it }
        val first = paging.load(LoadParams.Refresh(null, 2, false)) as LoadResult.Page
        assertThat(count).isEqualTo(3)
        assertThat(first.nextKey).isEqualTo(2)
        assertThat(first.data.single().topicId).isEqualTo(1L)
        val last = paging.load(LoadParams.Append(requireNotNull(first.nextKey), 2, false)) as LoadResult.Page
        server.takeRequest()
        assertThat(server.takeRequest().requestUrl?.queryParameter("from")).isEqualTo("2")
        assertThat(last.nextKey).isNull()
        assertThat(last.data.single().topicId).isEqualTo(2L)
    }

    @Test
    fun missingTotalUsesFullPageAndEmptyPageStops() = runTest {
        server.enqueue(MockResponse().setBody("""{"hits":[{"_source":{"id":1,"title":"一"}}]}"""))
        server.enqueue(MockResponse().setBody("""{"total":23,"hits":null}"""))
        assertThat(remote.search(SearchQuery("主题"), size = 1).hasMore).isTrue()
        assertThat(remote.search(SearchQuery("主题"), from = 1).hasMore).isFalse()
    }

    @Test
    fun errorsAreClassifiedWithoutExposingResponseText() = runTest {
        for ((code, expected) in listOf(
            500 to R.string.search_http_error,
            429 to R.string.search_rate_limit,
            200 to R.string.search_parse_error,
        )) {
            server.enqueue(MockResponse().setResponseCode(code).setBody("private response"))
            val error = runCatching { remote.search(SearchQuery("主题")) }.exceptionOrNull() as NodeFlowException
            assertThat(error.kind).isEqualTo(
                if (code == 200) NodeFlowException.Kind.Parse else NodeFlowException.Kind.Http,
            )
            assertThat(error.message).isEqualTo(expected.toString())
        }
    }
}
