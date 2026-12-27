package app.mystery0.nodeflow.data.search

import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.common.NodeFlowException
import app.mystery0.nodeflow.core.common.NodeFlowException.Kind
import app.mystery0.nodeflow.core.model.SearchPage
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchSortMode
import app.mystery0.nodeflow.core.model.SearchTopicHit
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal const val SEARCH_PAGE_SIZE = 20

class Sov2exRemoteDataSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val getString: (Int) -> String,
    baseUrl: String = "https://www.sov2ex.com/",
) {
    private val endpoint = baseUrl.toHttpUrl().newBuilder().addPathSegments("api/search").build()

    suspend fun search(query: SearchQuery, from: Int = 0, size: Int = SEARCH_PAGE_SIZE): SearchPage {
        val url = endpoint.newBuilder()
            .addQueryParameter("q", query.keyword.trim())
            .addQueryParameter("from", from.toString())
            .addQueryParameter("size", size.toString())
            .addQueryParameter("sort", query.sort.apiValue)
            .apply {
                if (query.sort == SearchSortMode.Latest) addQueryParameter("order", "0")
                if (query.node.isNotBlank()) addQueryParameter("node", query.node.trim())
                if (query.username.isNotBlank()) addQueryParameter("username", query.username.trim())
            }
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(networkError())
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val page = response.use { parse(it, from, size) }
                        continuation.resume(page)
                    } catch (_: IOException) {
                        continuation.resumeWithException(networkError())
                    } catch (error: NodeFlowException) {
                        continuation.resumeWithException(error)
                    }
                }
            })
        }
    }

    private fun networkError() = NodeFlowException(Kind.Network, getString(R.string.search_network_error))

    private fun parse(response: Response, from: Int, size: Int): SearchPage {
        if (!response.isSuccessful) {
            val message = if (response.code == 429) R.string.search_rate_limit else R.string.search_http_error
            throw NodeFlowException(Kind.Http, getString(message))
        }
        val result = try {
            json.decodeFromString<SearchResponse>(response.body.string())
        } catch (_: SerializationException) {
            throw NodeFlowException(Kind.Parse, getString(R.string.search_parse_error))
        }
        val hits = result.hits.orEmpty()
        val end = from + hits.size
        val total = result.total?.takeIf { it >= 0 }
        return SearchPage(
            total = total ?: end,
            items = hits.mapNotNull { it.toTopic() },
            hasMore = hits.isNotEmpty() && if (total != null) end < total else hits.size == size,
            consumedHits = hits.size,
        )
    }
}

@Serializable
private data class SearchResponse(val total: Int? = null, val hits: List<Hit>? = null)

@Serializable
private data class Hit(
    @SerialName("_id") val id: String? = null,
    @SerialName("_source") val source: Source? = null,
) {
    fun toTopic(): SearchTopicHit? {
        val topicId = source?.id?.takeIf { it > 0 } ?: id?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val title = source?.title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return SearchTopicHit(
            topicId = topicId,
            title = title,
            contentExcerpt = source.content.orEmpty().trim().replace(whitespace, " ").take(200),
            authorUsername = source.member.orEmpty().trim(),
            replyCount = source.replies?.coerceAtLeast(0) ?: 0,
            createdAtEpochSeconds = source.created?.let(::parseCreated),
        )
    }
}

@Serializable
private data class Source(
    val id: Long? = null,
    val title: String? = null,
    val content: String? = null,
    val member: String? = null,
    val replies: Int? = null,
    val created: String? = null,
)

private val whitespace = Regex("\\s+")

private fun parseCreated(value: String): Long? = try {
    OffsetDateTime.parse(value).toEpochSecond()
} catch (_: DateTimeException) {
    try {
        LocalDateTime.parse(value).toEpochSecond(ZoneOffset.UTC)
    } catch (_: DateTimeException) {
        null
    }
}
