package com.example.data.remote

import android.util.Xml
import com.example.data.remote.NetworkHttpClient.withOptionalBasicAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

data class OpdsFacetLink(
    val title: String,
    val href: String,
    val count: Int? = null,
    val isActive: Boolean = false
)

data class OpdsFacetGroup(
    val title: String,
    val links: List<OpdsFacetLink>
)

data class OpdsSectionGroup(
    val id: String,
    val title: String,
    val itemCount: Int? = null,
    val moreUrl: String? = null,
    val nextPageUrl: String? = null,
    val navigationItems: List<OpdsEntry> = emptyList(),
    val publications: List<OpdsEntry> = emptyList()
)

data class OpdsEntry(
    val id: String,
    val title: String,
    val author: String = "",
    val summary: String = "",
    val groupTitle: String = "",
    val groupTitles: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val sizeBytes: Long = 0L,
    val updatedEpochMs: Long = 0L,
    val pageCount: Int = 0,
    val itemCount: Int? = null,
    val coverUrl: String? = null,
    val thumbnailUrl: String? = null,
    val subsectionUrl: String? = null,
    val acquisitionUrl: String? = null,
    val acquisitionMime: String? = null,
    val isAcquisitionBook: Boolean = false,
    val publicationManifestUrl: String? = null,
    val children: List<OpdsEntry> = emptyList(),
    val navRole: String = ""
)

data class OpdsFeed(
    val title: String,
    val entries: List<OpdsEntry>,
    val nextPageUrl: String? = null,
    val searchUrlTemplate: String? = null,
    val facets: List<OpdsFacetGroup> = emptyList(),
    val subtitle: String = "",
    val feedUrl: String = "",
    val isOpds2: Boolean = false,
    val startUrl: String? = null,
    val upUrl: String? = null,
    val prevPageUrl: String? = null,
    val navigationItems: List<OpdsEntry> = emptyList(),
    val subsections: List<OpdsEntry> = emptyList(),
    val publications: List<OpdsEntry> = emptyList(),
    val groups: List<OpdsSectionGroup> = emptyList(),
    val isKomgaRootCatalog: Boolean = false
) {
    val allBooks: List<OpdsEntry>
        get() {
            val byKey = LinkedHashMap<String, OpdsEntry>()
            val groupsByKey = LinkedHashMap<String, LinkedHashSet<String>>()

            fun addBook(book: OpdsEntry, fallbackGroup: String) {
                val k = (book.acquisitionUrl ?: book.publicationManifestUrl ?: book.id).trim()
                if (k.isBlank()) return
                val grpSet = groupsByKey.getOrPut(k) { LinkedHashSet() }
                book.groupTitles.filter { it.isNotBlank() }.forEach { grpSet.add(it) }
                if (book.groupTitle.isNotBlank()) grpSet.add(book.groupTitle)
                if (fallbackGroup.isNotBlank()) grpSet.add(fallbackGroup)

                val prev = byKey[k]
                if (prev == null) {
                    byKey[k] = book.copy(
                        groupTitle = book.groupTitle.ifBlank { fallbackGroup },
                        groupTitles = grpSet.toList()
                    )
                } else {
                    byKey[k] = prev.copy(
                        author = prev.author.ifBlank { book.author },
                        summary = prev.summary.ifBlank { book.summary },
                        groupTitle = prev.groupTitle.ifBlank { book.groupTitle.ifBlank { fallbackGroup } },
                        groupTitles = grpSet.toList(),
                        tags = (prev.tags + book.tags).distinct(),
                        sizeBytes = maxOf(prev.sizeBytes, book.sizeBytes),
                        updatedEpochMs = maxOf(prev.updatedEpochMs, book.updatedEpochMs),
                        pageCount = maxOf(prev.pageCount, book.pageCount),
                        thumbnailUrl = prev.thumbnailUrl ?: book.thumbnailUrl,
                        coverUrl = prev.coverUrl ?: book.coverUrl
                    )
                }
            }

            publications.forEach { addBook(it, "") }
            groups.forEach { group ->
                group.publications.forEach { addBook(it, group.title) }
            }
            return byKey.values.toList()
        }

    val isPureNavigationFeed: Boolean
        get() = publications.isEmpty() && groups.isEmpty() && (subsections.isNotEmpty() || navigationItems.isNotEmpty())
}

data class OpdsCrawlResult(
    val rootTitle: String,
    val books: List<OpdsEntry>,
    val visitedFeedCount: Int
)

class OpdsClient {

    suspend fun fetchFeed(
        feedUrl: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): Result<OpdsFeed> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = LanNetworkHelper.normalizeHttpUrl(feedUrl)
            if (normalizedUrl.isBlank()) error("请填写 OPDS 地址")
            val httpClient = NetworkHttpClient.clientWithBasicAuth(normalizedUrl, username, password, trustSelfSigned)
            val request = Request.Builder()
                .url(normalizedUrl)
                .withOptionalBasicAuth(username, password)
                .header(
                    "Accept",
                    "application/opds+json, application/atom+xml, application/xml, application/json, */*"
                )
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("OPDS HTTP ${response.code}: ${response.message}")
                val finalBaseUrl = response.request.url.toString()
                val contentType = response.header("Content-Type").orEmpty()
                val body = response.body?.string() ?: error("Empty OPDS feed")
                logRawFeedDiagnostic(finalBaseUrl, contentType, body)
                parseFeedPayload(finalBaseUrl, contentType, body)
            }
        }
    }

    /**
     * Fetches and adapts an OPDS feed for interactive Directory Browser display.
     * - OPDS 1.2 (Atom XML) feeds are returned completely untouched.
     * - OPDS 2.0 Komga root catalogs remove top Recommended/Browse wrappers, surface Chinese
     *   menu entries (全部系列 / 最新系列 / 最新书籍 / 全部书库), and preserve inline
     *   继续阅读 (Keep Reading) + 待读队列 (On Deck) preview shelves.
     */
    suspend fun fetchFeedForBrowser(
        feedUrl: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true,
        isRootEntry: Boolean = false
    ): Result<OpdsFeed> = withContext(Dispatchers.IO) {
        if (feedUrl.startsWith(KOMGA_VIRTUAL_ALL_SERIES_PREFIX)) {
            val browseUrl = feedUrl.removePrefix(KOMGA_VIRTUAL_ALL_SERIES_PREFIX)
            return@withContext fetchVirtualAllSeriesFeed(
                virtualUrl = feedUrl,
                browseUrl = browseUrl,
                username = username,
                password = password,
                trustSelfSigned = trustSelfSigned
            )
        }

        val primaryResult = fetchFeed(feedUrl, username, password, trustSelfSigned)
        val primaryFeed = primaryResult.getOrNull()
        if (primaryFeed == null) {
            if (!isRootEntry) {
                val errMsg = primaryResult.exceptionOrNull()?.message.orEmpty()
                if (errMsg.contains("404")) {
                    val altResult = fetchSubFeedWith404Fallback(
                        failedUrl = feedUrl,
                        username = username,
                        password = password,
                        trustSelfSigned = trustSelfSigned
                    )
                    if (altResult != null) return@withContext altResult
                }
            }
            return@withContext primaryResult
        }

        if (!primaryFeed.isOpds2) {
            return@withContext Result.success(primaryFeed)
        }
        if (!isRootEntry) {
            return@withContext Result.success(adaptOpds2SubFeed(primaryFeed))
        }
        if (!isLikelyKomgaCatalog(primaryFeed)) {
            return@withContext Result.success(adaptOpds2SubFeed(primaryFeed))
        }

        val resolvedRootUrl = primaryFeed.feedUrl.ifBlank { LanNetworkHelper.normalizeHttpUrl(feedUrl) }
        val normRoot = normalizeCrawlUrl(resolvedRootUrl)
        val v2Base = extractKomgaOpds2BaseUrl(resolvedRootUrl)

        val recommendedNavUrl = (findKomgaRecommendedUrl(primaryFeed) ?: v2Base?.let { "$it/recommended" })
            ?.takeIf { normalizeCrawlUrl(it) != normRoot }
        val browseNavUrl = (findKomgaBrowseUrl(primaryFeed) ?: v2Base?.let { "$it/libraries" })
            ?.takeIf { normalizeCrawlUrl(it) != normRoot }

        val (recommendedFeed, browseFeed) = coroutineScope {
            val recDef = recommendedNavUrl?.let { url ->
                async { fetchFeed(url, username, password, trustSelfSigned).getOrNull() }
            }
            val browseDef = browseNavUrl?.let { url ->
                async { fetchFeed(url, username, password, trustSelfSigned).getOrNull() }
            }
            Pair(recDef?.await(), browseDef?.await())
        }

        val hasKeepReading = hasKomgaGroup(primaryFeed, KOMGA_KEEP_READING_KEYS) ||
            (recommendedFeed != null && hasKomgaGroup(recommendedFeed, KOMGA_KEEP_READING_KEYS)) ||
            (browseFeed != null && hasKomgaGroup(browseFeed, KOMGA_KEEP_READING_KEYS))
        val hasOnDeck = hasKomgaGroup(primaryFeed, KOMGA_ON_DECK_KEYS) ||
            (recommendedFeed != null && hasKomgaGroup(recommendedFeed, KOMGA_ON_DECK_KEYS)) ||
            (browseFeed != null && hasKomgaGroup(browseFeed, KOMGA_ON_DECK_KEYS))

        val hasAllSeriesInFeeds = hasKomgaNavigationOrGroup(
            feeds = listOfNotNull(primaryFeed, recommendedFeed, browseFeed),
            titleKeys = KOMGA_ALL_SERIES_KEYS,
            urlSuffixes = arrayOf("/libraries/series", "/opds/v2/series")
        )

        val (keepReadingFeed, onDeckFeed, probedAllSeriesUrl) = if (v2Base != null) {
            coroutineScope {
                val krDef = if (!hasKeepReading) {
                    async {
                        val libUrl = "$v2Base/libraries/keep-reading"
                        val bookUrl = "$v2Base/books/keep-reading"
                        fetchFirstValidFeed(listOf(libUrl, bookUrl), normRoot, username, password, trustSelfSigned)
                    }
                } else null
                val odDef = if (!hasOnDeck) {
                    async {
                        val libUrl = "$v2Base/libraries/on-deck"
                        val bookUrl = "$v2Base/books/on-deck"
                        fetchFirstValidFeed(listOf(libUrl, bookUrl), normRoot, username, password, trustSelfSigned)
                    }
                } else null
                val seriesDef = if (!hasAllSeriesInFeeds) {
                    async {
                        val candidates = listOf("$v2Base/libraries/series", "$v2Base/series")
                        val found = candidates.firstOrNull { cand ->
                            normalizeCrawlUrl(cand) != normRoot &&
                                fetchFeed(cand, username, password, trustSelfSigned).isSuccess
                        }
                        found ?: browseNavUrl?.let { "$KOMGA_VIRTUAL_ALL_SERIES_PREFIX$it" }
                    }
                } else null
                Triple(krDef?.await(), odDef?.await(), seriesDef?.await())
            }
        } else {
            Triple(null, null, null)
        }

        Result.success(
            adaptKomgaOpds2RootFeed(
                rootFeed = primaryFeed,
                recommendedFeed = recommendedFeed,
                browseFeed = browseFeed,
                keepReadingFeed = keepReadingFeed,
                onDeckFeed = onDeckFeed,
                resolvedAllSeriesUrl = probedAllSeriesUrl
            )
        )
    }

    private suspend fun fetchFirstValidFeed(
        candidates: List<String>,
        normRoot: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean
    ): OpdsFeed? {
        for (url in candidates) {
            if (normalizeCrawlUrl(url) == normRoot) continue
            val res = fetchFeed(url, username, password, trustSelfSigned)
            if (res.isSuccess) return res.getOrNull()
        }
        return null
    }

    private suspend fun fetchSubFeedWith404Fallback(
        failedUrl: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean
    ): Result<OpdsFeed>? {
        val noQuery = failedUrl.substringBefore('?')
        val querySuffix = if (failedUrl.contains('?')) "?" + failedUrl.substringAfter('?') else ""
        val trimmedPath = noQuery.trimEnd('/')
        val lowerPath = trimmedPath.lowercase(Locale.US)
        val v2Base = extractKomgaOpds2BaseUrl(failedUrl)

        val altCandidates = when {
            lowerPath.endsWith("/opds/v2/series") -> listOfNotNull(
                v2Base?.let { "$it/libraries/series$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/libraries/series") -> listOfNotNull(
                v2Base?.let { "$it/series$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/series/latest") -> listOfNotNull(
                v2Base?.let { "$it/libraries/series/latest$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/libraries/series/latest") -> listOfNotNull(
                v2Base?.let { "$it/series/latest$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/books/latest") -> listOfNotNull(
                v2Base?.let { "$it/libraries/books/latest$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/libraries/books/latest") -> listOfNotNull(
                v2Base?.let { "$it/books/latest$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/books/keep-reading") -> listOfNotNull(
                v2Base?.let { "$it/libraries/keep-reading$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/libraries/keep-reading") -> listOfNotNull(
                v2Base?.let { "$it/books/keep-reading$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/books/on-deck") -> listOfNotNull(
                v2Base?.let { "$it/libraries/on-deck$querySuffix" }
            )
            lowerPath.endsWith("/opds/v2/libraries/on-deck") -> listOfNotNull(
                v2Base?.let { "$it/books/on-deck$querySuffix" }
            )
            else -> emptyList()
        }

        for (alt in altCandidates) {
            val res = fetchFeed(alt, username, password, trustSelfSigned)
            val feed = res.getOrNull()
            if (feed != null) {
                return Result.success(if (feed.isOpds2) adaptOpds2SubFeed(feed) else feed)
            }
        }

        if ((lowerPath.endsWith("/opds/v2/series") || lowerPath.endsWith("/opds/v2/libraries/series")) &&
            v2Base != null
        ) {
            return fetchVirtualAllSeriesFeed(
                virtualUrl = "$KOMGA_VIRTUAL_ALL_SERIES_PREFIX$v2Base/libraries",
                browseUrl = "$v2Base/libraries",
                username = username,
                password = password,
                trustSelfSigned = trustSelfSigned
            )
        }
        return null
    }

    private suspend fun fetchVirtualAllSeriesFeed(
        virtualUrl: String,
        browseUrl: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean
    ): Result<OpdsFeed> = runCatching {
        val librariesFeed = fetchFeed(browseUrl, username, password, trustSelfSigned).getOrThrow()

        // If /opds/v2/libraries already contains an explicit "All Series" link, load it directly
        val directAllSeriesUrl = librariesFeed.navigationItems
            .firstOrNull { it.title.trim().lowercase(Locale.US) in KOMGA_ALL_SERIES_KEYS }
            ?.subsectionUrl
        if (!directAllSeriesUrl.isNullOrBlank() &&
            normalizeCrawlUrl(directAllSeriesUrl) != normalizeCrawlUrl(browseUrl)
        ) {
            val directFeed = fetchFeed(directAllSeriesUrl, username, password, trustSelfSigned).getOrNull()
            if (directFeed != null) {
                return@runCatching adaptOpds2SubFeed(directFeed.copy(title = "全部系列"))
            }
        }

        val excludedTitles = KOMGA_WRAPPER_KEYS +
            KOMGA_KEEP_READING_KEYS +
            KOMGA_ON_DECK_KEYS +
            KOMGA_ALL_LIBRARIES_KEYS +
            KOMGA_LATEST_SERIES_KEYS +
            KOMGA_LATEST_BOOKS_KEYS +
            setOf("collections", "read lists", "readlists")

        val libraryEntries = librariesFeed.navigationItems.filter { nav ->
            val lower = nav.title.trim().lowercase(Locale.US)
            val path = nav.subsectionUrl.orEmpty().substringBefore('?').trimEnd('/').lowercase(Locale.US)
            !nav.subsectionUrl.isNullOrBlank() &&
                lower !in excludedTitles &&
                !path.endsWith("/libraries") &&
                !path.endsWith("/collections") &&
                !path.endsWith("/readlists") &&
                !path.endsWith("/keep-reading") &&
                !path.endsWith("/on-deck") &&
                !path.endsWith("/latest")
        }

        val libFeeds = coroutineScope {
            libraryEntries.take(20).map { lib ->
                async { fetchFeed(lib.subsectionUrl!!, username, password, trustSelfSigned).getOrNull() }
            }.awaitAll().filterNotNull()
        }

        val collectedSeries = LinkedHashMap<String, OpdsEntry>()
        val extraSeriesFeeds = coroutineScope {
            libFeeds.mapNotNull { lf ->
                lf.navigationItems.firstOrNull {
                    it.title.trim().lowercase(Locale.US) in KOMGA_ALL_SERIES_KEYS && !it.subsectionUrl.isNullOrBlank()
                }?.subsectionUrl?.let { url ->
                    async { fetchFeed(url, username, password, trustSelfSigned).getOrNull() }
                }
            }.awaitAll().filterNotNull()
        }

        val sourceFeeds = if (extraSeriesFeeds.isNotEmpty()) extraSeriesFeeds else libFeeds
        sourceFeeds.forEach { srcFeed ->
            val candidates = buildList {
                addAll(srcFeed.navigationItems)
                srcFeed.groups.forEach { grp ->
                    val gLower = grp.title.trim().lowercase(Locale.US)
                    if (gLower !in KOMGA_KEEP_READING_KEYS && gLower !in KOMGA_ON_DECK_KEYS) {
                        addAll(grp.navigationItems)
                        if (gLower in KOMGA_ALL_SERIES_KEYS) {
                            addAll(grp.publications)
                        }
                    }
                }
            }
            candidates.forEach { item ->
                val lower = item.title.trim().lowercase(Locale.US)
                if (lower in excludedTitles || lower in KOMGA_ALL_SERIES_KEYS) return@forEach
                val key = (item.subsectionUrl ?: item.acquisitionUrl ?: item.id).trim()
                if (key.isNotBlank() && !collectedSeries.containsKey(key)) {
                    collectedSeries[key] = translateEntryRecursive(item)
                }
            }
        }

        val seriesList = collectedSeries.values.toList()
        OpdsFeed(
            title = "全部系列",
            subtitle = if (seriesList.isNotEmpty()) "汇总自 ${libFeeds.size} 个书库" else "",
            feedUrl = virtualUrl,
            isOpds2 = true,
            entries = seriesList.filter { !it.isAcquisitionBook },
            navigationItems = seriesList,
            subsections = seriesList.filter { !it.isAcquisitionBook },
            isKomgaRootCatalog = false
        )
    }

    /**
     * Crawls an OPDS 1.2 / 2.0 catalog tree from [rootUrl] to index all available works
     * across directory subsections, groups, navigation links, and pagination links
     * for LANraragi-style bookshelf presentation.
     */
    suspend fun crawlCatalogWorks(
        rootUrl: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true,
        maxFeeds: Int = 90,
        maxDepth: Int = 4
    ): Result<OpdsCrawlResult> = withContext(Dispatchers.IO) {
        runCatching {
            val startNormalized = normalizeCrawlUrl(LanNetworkHelper.normalizeHttpUrl(rootUrl))
            if (startNormalized.isBlank()) error("请填写 OPDS 地址")

            data class CrawlTask(
                val url: String,
                val depth: Int,
                val inheritedGroup: String
            )

            val visitedFeeds = HashSet<String>()
            val queue = ArrayDeque<CrawlTask>()
            val queuedOrVisited = HashSet<String>()
            val booksByKey = LinkedHashMap<String, OpdsEntry>()
            var rootTitle = "OPDS 书库"
            var firstFeedDone = false

            fun enqueue(url: String?, depth: Int, groupHint: String) {
                if (url.isNullOrBlank() || depth > maxDepth) return
                if (url.contains('{') && url.contains('}')) return
                val normalized = normalizeCrawlUrl(url)
                if (normalized.isBlank()) return
                if (visitedFeeds.size + queue.size >= maxFeeds * 2) return
                if (queuedOrVisited.add(normalized)) {
                    queue.addLast(CrawlTask(url = normalized, depth = depth, inheritedGroup = groupHint))
                }
            }

            fun recordBook(entry: OpdsEntry, fallbackGroup: String) {
                if (!entry.isAcquisitionBook) return
                val key = (entry.acquisitionUrl ?: entry.publicationManifestUrl ?: entry.id).trim()
                if (key.isBlank()) return
                val effectiveGroup = entry.groupTitle.ifBlank { fallbackGroup }
                val mergedGroups = LinkedHashSet<String>().apply {
                    addAll(entry.groupTitles.filter { it.isNotBlank() })
                    if (effectiveGroup.isNotBlank()) add(effectiveGroup)
                }.toList()
                val normalizedEntry = entry.copy(
                    groupTitle = effectiveGroup,
                    groupTitles = mergedGroups
                )
                val prev = booksByKey[key]
                if (prev == null) {
                    booksByKey[key] = normalizedEntry
                } else {
                    val combinedGroups = (prev.groupTitles + normalizedEntry.groupTitles)
                        .filter { it.isNotBlank() }
                        .distinct()
                    booksByKey[key] = prev.copy(
                        author = prev.author.ifBlank { normalizedEntry.author },
                        summary = prev.summary.ifBlank { normalizedEntry.summary },
                        groupTitle = prev.groupTitle.ifBlank { normalizedEntry.groupTitle },
                        groupTitles = combinedGroups,
                        tags = (prev.tags + normalizedEntry.tags).distinct(),
                        sizeBytes = maxOf(prev.sizeBytes, normalizedEntry.sizeBytes),
                        updatedEpochMs = maxOf(prev.updatedEpochMs, normalizedEntry.updatedEpochMs),
                        pageCount = maxOf(prev.pageCount, normalizedEntry.pageCount),
                        thumbnailUrl = prev.thumbnailUrl ?: normalizedEntry.thumbnailUrl,
                        coverUrl = prev.coverUrl ?: normalizedEntry.coverUrl
                    )
                }
            }

            enqueue(startNormalized, depth = 0, groupHint = "")
            val gate = Semaphore(3)

            while (queue.isNotEmpty() && visitedFeeds.size < maxFeeds) {
                val batch = mutableListOf<CrawlTask>()
                while (queue.isNotEmpty() && batch.size < 4 && visitedFeeds.size + batch.size < maxFeeds) {
                    val next = queue.removeFirst()
                    if (visitedFeeds.add(next.url)) {
                        batch.add(next)
                    }
                }
                if (batch.isEmpty()) break

                val results = coroutineScope {
                    batch.map { task ->
                        async {
                            gate.withPermit {
                                val res = fetchFeed(task.url, username, password, trustSelfSigned)
                                task to res
                            }
                        }
                    }.awaitAll()
                }

                for ((task, res) in results) {
                    val feed = res.getOrNull()
                    if (feed == null) {
                        if (!firstFeedDone && task.depth == 0) {
                            res.exceptionOrNull()?.let { throw it }
                        }
                        continue
                    }
                    if (!firstFeedDone) {
                        firstFeedDone = true
                        rootTitle = feed.title.ifBlank { rootTitle }
                    }

                    val feedGroupHint = task.inheritedGroup.ifBlank {
                        if (task.depth == 0) "" else feed.title
                    }

                    feed.publications.forEach { recordBook(it, feedGroupHint) }

                    feed.groups.forEach { group ->
                        val groupLabel = group.title.ifBlank { feedGroupHint }
                        group.publications.forEach { recordBook(it, groupLabel) }
                        if (!group.moreUrl.isNullOrBlank()) {
                            enqueue(group.moreUrl, task.depth + 1, groupLabel)
                        }
                        if (!group.nextPageUrl.isNullOrBlank()) {
                            enqueue(group.nextPageUrl, task.depth, groupLabel)
                        }
                        group.navigationItems.forEach { nav ->
                            if (nav.isAcquisitionBook) {
                                recordBook(nav, groupLabel)
                            } else {
                                enqueue(nav.subsectionUrl, task.depth + 1, nav.title.ifBlank { groupLabel })
                            }
                            enqueueNavChildren(nav, task.depth + 2, groupLabel) { childUrl, d, g ->
                                enqueue(childUrl, d, g)
                            }
                        }
                    }

                    feed.subsections.forEach { sub ->
                        if (sub.isAcquisitionBook) {
                            recordBook(sub, feedGroupHint)
                        } else {
                            enqueue(sub.subsectionUrl, task.depth + 1, sub.title.ifBlank { feedGroupHint })
                        }
                    }

                    feed.navigationItems.forEach { nav ->
                        if (nav.isAcquisitionBook) {
                            recordBook(nav, feedGroupHint)
                        } else {
                            enqueue(nav.subsectionUrl, task.depth + 1, nav.title.ifBlank { feedGroupHint })
                        }
                        enqueueNavChildren(nav, task.depth + 2, nav.title.ifBlank { feedGroupHint }) { childUrl, d, g ->
                            enqueue(childUrl, d, g)
                        }
                    }

                    if (!feed.nextPageUrl.isNullOrBlank()) {
                        // Pagination stays at same logical depth
                        enqueue(feed.nextPageUrl, task.depth, feedGroupHint)
                    }
                }
            }

            OpdsCrawlResult(
                rootTitle = rootTitle,
                books = booksByKey.values.toList(),
                visitedFeedCount = visitedFeeds.size
            )
        }
    }

    private fun enqueueNavChildren(
        nav: OpdsEntry,
        depth: Int,
        groupHint: String,
        enqueueFn: (String?, Int, String) -> Unit
    ) {
        nav.children.forEach { child ->
            if (!child.isAcquisitionBook) {
                enqueueFn(child.subsectionUrl, depth, child.title.ifBlank { groupHint })
            }
            if (child.children.isNotEmpty()) {
                enqueueNavChildren(child, depth + 1, child.title.ifBlank { groupHint }, enqueueFn)
            }
        }
    }

    suspend fun resolvePublicationAcquisition(
        manifestUrl: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): Result<OpdsEntry?> = withContext(Dispatchers.IO) {
        runCatching {
            val feed = fetchFeed(manifestUrl, username, password, trustSelfSigned).getOrThrow()
            feed.publications.firstOrNull { it.isAcquisitionBook && !it.acquisitionUrl.isNullOrBlank() }
                ?: feed.entries.firstOrNull { it.isAcquisitionBook && !it.acquisitionUrl.isNullOrBlank() }
        }
    }

    suspend fun downloadBytes(
        url: String,
        username: String = "",
        password: String = "",
        trustSelfSigned: Boolean = true
    ): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = LanNetworkHelper.normalizeHttpUrl(url)
            val httpClient = NetworkHttpClient.clientWithBasicAuth(normalizedUrl, username, password, trustSelfSigned)
            val request = Request.Builder()
                .url(normalizedUrl)
                .withOptionalBasicAuth(username, password)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                response.body?.bytes()
            }
        }.getOrNull()
    }

    suspend fun downloadAcquisitionFile(
        url: String,
        username: String = "",
        password: String = "",
        destFile: File,
        trustSelfSigned: Boolean = true,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = LanNetworkHelper.normalizeHttpUrl(url)
            val httpClient = NetworkHttpClient.clientWithBasicAuth(normalizedUrl, username, password, trustSelfSigned)
            val request = Request.Builder()
                .url(normalizedUrl)
                .withOptionalBasicAuth(username, password)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty acquisition body")
                val total = body.contentLength()
                val tmp = File(destFile.parentFile, "${destFile.name}.part")
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            copied += read
                            onProgress(copied, total)
                        }
                    }
                }
                if (destFile.exists()) destFile.delete()
                tmp.renameTo(destFile)
                destFile
            }
        }
    }

    internal fun parseOpds1AtomXml(baseUrl: String, xml: String): OpdsFeed {
        val androidParser = runCatching { Xml.newPullParser() }.getOrNull()
        if (androidParser != null) {
            return parseOpds1WithPullParser(baseUrl, xml, androidParser)
        }
        return parseOpds1WithDomFallback(baseUrl, xml)
    }

    private fun parseOpds1WithPullParser(baseUrl: String, xml: String, parser: XmlPullParser): OpdsFeed {
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var feedTitle = "OPDS 目录"
        var feedSubtitle = ""
        var startUrl: String? = null
        var upUrl: String? = null
        var prevPageUrl: String? = null
        var nextPageUrl: String? = null
        var searchUrl: String? = null
        val facetMap = LinkedHashMap<String, MutableList<OpdsFacetLink>>()
        val subsections = mutableListOf<OpdsEntry>()
        val publications = mutableListOf<OpdsEntry>()

        var inEntry = false
        var currentTag = ""
        var entryId = ""
        var entryTitle = ""
        val entryAuthors = mutableListOf<String>()
        var currentAuthorName = ""
        val entryTags = LinkedHashSet<String>()
        var entryUpdatedRaw = ""
        var entryPublishedRaw = ""
        var entrySummary = ""
        var coverUrl: String? = null
        var thumbUrl: String? = null
        var subsectionUrl: String? = null
        var acquisitionUrl: String? = null
        var acquisitionMime: String? = null
        var acquisitionPriority = -1
        var acquisitionSizeBytes = 0L
        var itemCount: Int? = null
        var inAuthor = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfterLast(':').lowercase()
                    currentTag = tag
                    when (tag) {
                        "entry" -> {
                            inEntry = true
                            entryId = ""
                            entryTitle = ""
                            entryAuthors.clear()
                            currentAuthorName = ""
                            entryTags.clear()
                            entryUpdatedRaw = ""
                            entryPublishedRaw = ""
                            entrySummary = ""
                            coverUrl = null
                            thumbUrl = null
                            subsectionUrl = null
                            acquisitionUrl = null
                            acquisitionMime = null
                            acquisitionPriority = -1
                            acquisitionSizeBytes = 0L
                            itemCount = null
                        }
                        "author" -> {
                            inAuthor = true
                            currentAuthorName = ""
                        }
                        "category" -> if (inEntry) {
                            val label = parser.getAttributeValue(null, "label").orEmpty().trim()
                            val term = parser.getAttributeValue(null, "term").orEmpty().trim()
                            val tagVal = label.ifBlank { term }
                            if (tagVal.isNotBlank()) entryTags.add(tagVal)
                        }
                        "link" -> {
                            val rel = parser.getAttributeValue(null, "rel").orEmpty()
                            val href = parser.getAttributeValue(null, "href").orEmpty()
                            val type = parser.getAttributeValue(null, "type").orEmpty()
                            val titleAttr = parser.getAttributeValue(null, "title").orEmpty()
                            val lengthAttr = parser.getAttributeValue(null, "length")?.toLongOrNull() ?: 0L
                            val thrCount = getAttributeByLocalName(parser, "count")?.toIntOrNull()

                            if (!inEntry) {
                                when {
                                    rel == "next" -> nextPageUrl = resolveUrl(baseUrl, href)
                                    rel == "previous" || rel == "prev" -> prevPageUrl = resolveUrl(baseUrl, href)
                                    rel == "start" -> startUrl = resolveUrl(baseUrl, href)
                                    rel == "up" -> upUrl = resolveUrl(baseUrl, href)
                                    rel == "search" && (type.contains("opensearch", true) || href.contains('{') || type.contains("atom", true)) -> {
                                        if (searchUrl == null || type.contains("opensearch", true) || href.contains('{')) {
                                            searchUrl = resolveTemplateUrl(baseUrl, href)
                                        }
                                    }
                                    rel.contains("facet", ignoreCase = true) && href.isNotBlank() -> {
                                        val groupTitle = getAttributeByLocalName(parser, "facetGroup")?.ifBlank { "筛选" } ?: "筛选"
                                        val isActive = getAttributeByLocalName(parser, "activeFacet")
                                            ?.equals("true", ignoreCase = true) == true
                                        facetMap.getOrPut(groupTitle) { mutableListOf() }.add(
                                            OpdsFacetLink(
                                                title = titleAttr.ifBlank { "选项" },
                                                href = resolveUrl(baseUrl, href),
                                                count = thrCount,
                                                isActive = isActive
                                            )
                                        )
                                    }
                                }
                            } else if (href.isNotBlank()) {
                                val resolved = resolveUrl(baseUrl, href)
                                when {
                                    rel.contains("acquisition", ignoreCase = true) -> {
                                        val prio = mimePriority(type, href, hasAcquisitionRel = true)
                                        if (acquisitionUrl == null || prio > acquisitionPriority) {
                                            acquisitionUrl = resolved
                                            acquisitionMime = type.ifBlank { null }
                                            acquisitionPriority = prio
                                            if (lengthAttr > 0L) acquisitionSizeBytes = lengthAttr
                                        } else if (acquisitionSizeBytes <= 0L && lengthAttr > 0L) {
                                            acquisitionSizeBytes = lengthAttr
                                        }
                                    }
                                    rel == "http://opds-spec.org/image" || rel == "image" -> coverUrl = resolved
                                    rel == "http://opds-spec.org/image/thumbnail" || rel == "thumbnail" -> thumbUrl = resolved
                                    rel == "subsection" ||
                                        rel == "http://opds-spec.org/crawlable" ||
                                        (type.contains("atom+xml", ignoreCase = true) &&
                                            !rel.equals("self", ignoreCase = true) &&
                                            !rel.equals("alternate", ignoreCase = true) &&
                                            !rel.contains("facet", ignoreCase = true)) -> {
                                        if (subsectionUrl == null) {
                                            subsectionUrl = resolved
                                            if (thrCount != null) itemCount = thrCount
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        if (!inEntry) {
                            when (currentTag) {
                                "title" -> if (feedTitle == "OPDS 目录") feedTitle = text
                                "subtitle" -> if (feedSubtitle.isEmpty()) feedSubtitle = text
                            }
                        } else {
                            when (currentTag) {
                                "id" -> entryId += text
                                "title" -> entryTitle += text
                                "name" -> if (inAuthor) currentAuthorName += text
                                "updated" -> entryUpdatedRaw += text
                                "published", "issued" -> entryPublishedRaw += text
                                "summary", "content" -> if (entrySummary.isEmpty()) entrySummary = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfterLast(':').lowercase()
                    if (tag == "author") {
                        inAuthor = false
                        val cleanAuthor = currentAuthorName.trim()
                        if (cleanAuthor.isNotBlank()) entryAuthors.add(cleanAuthor)
                        currentAuthorName = ""
                    }
                    if (tag == "entry" && inEntry) {
                        inEntry = false
                        val id = entryId.ifBlank { subsectionUrl ?: acquisitionUrl ?: entryTitle }
                        val updatedMs = parseIsoTimestampMs(entryPublishedRaw.ifBlank { entryUpdatedRaw })
                            .takeIf { it > 0L } ?: parseIsoTimestampMs(entryUpdatedRaw)
                        val entry = OpdsEntry(
                            id = id,
                            title = entryTitle.ifBlank { "未命名条目" },
                            author = entryAuthors.distinct().joinToString(", "),
                            summary = entrySummary,
                            tags = entryTags.toList(),
                            sizeBytes = acquisitionSizeBytes,
                            updatedEpochMs = updatedMs,
                            itemCount = itemCount,
                            coverUrl = coverUrl ?: thumbUrl,
                            thumbnailUrl = thumbUrl ?: coverUrl,
                            subsectionUrl = subsectionUrl,
                            acquisitionUrl = acquisitionUrl,
                            acquisitionMime = acquisitionMime,
                            isAcquisitionBook = acquisitionUrl != null
                        )
                        if (entry.isAcquisitionBook) {
                            publications.add(entry)
                        } else {
                            subsections.add(entry)
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }

        val combinedEntries = subsections + publications
        return OpdsFeed(
            title = feedTitle,
            subtitle = feedSubtitle,
            feedUrl = baseUrl,
            isOpds2 = false,
            entries = combinedEntries,
            subsections = subsections,
            publications = publications,
            startUrl = startUrl,
            upUrl = upUrl,
            prevPageUrl = prevPageUrl,
            nextPageUrl = nextPageUrl,
            searchUrlTemplate = searchUrl,
            facets = facetMap.entries.map { (g, links) -> OpdsFacetGroup(g, links) }
        )
    }

    private fun getAttributeByLocalName(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            val attrName = parser.getAttributeName(i) ?: continue
            if (attrName == localName || attrName.substringAfterLast(':') == localName) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun parseOpds1WithDomFallback(baseUrl: String, xml: String): OpdsFeed {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = doc.documentElement
        var feedTitle = "OPDS 目录"
        var feedSubtitle = ""
        var startUrl: String? = null
        var upUrl: String? = null
        var prevPageUrl: String? = null
        var nextPageUrl: String? = null
        var searchUrl: String? = null
        val facetMap = LinkedHashMap<String, MutableList<OpdsFacetLink>>()
        val subsections = mutableListOf<OpdsEntry>()
        val publications = mutableListOf<OpdsEntry>()

        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            val tag = el.tagName.substringAfterLast(':').lowercase()
            when (tag) {
                "title" -> if (feedTitle == "OPDS 目录") {
                    feedTitle = el.textContent.trim().ifBlank { feedTitle }
                }
                "subtitle" -> if (feedSubtitle.isEmpty()) {
                    feedSubtitle = el.textContent.trim()
                }
                "link" -> {
                    val rel = el.getAttribute("rel")
                    val href = el.getAttribute("href")
                    val type = el.getAttribute("type")
                    val titleAttr = el.getAttribute("title")
                    when {
                        rel == "next" -> nextPageUrl = resolveUrl(baseUrl, href)
                        rel == "previous" || rel == "prev" -> prevPageUrl = resolveUrl(baseUrl, href)
                        rel == "start" -> startUrl = resolveUrl(baseUrl, href)
                        rel == "up" -> upUrl = resolveUrl(baseUrl, href)
                        rel == "search" && (type.contains("opensearch", true) || href.contains('{') || type.contains("atom", true)) -> {
                            if (searchUrl == null || type.contains("opensearch", true) || href.contains('{')) {
                                searchUrl = resolveTemplateUrl(baseUrl, href)
                            }
                        }
                        rel.contains("facet", ignoreCase = true) && href.isNotBlank() -> {
                            val groupTitle = getDomAttrLocal(el, "facetGroup")?.ifBlank { "筛选" } ?: "筛选"
                            val isActive = getDomAttrLocal(el, "activeFacet")
                                ?.equals("true", ignoreCase = true) == true
                            val count = getDomAttrLocal(el, "count")?.toIntOrNull()
                            facetMap.getOrPut(groupTitle) { mutableListOf() }.add(
                                OpdsFacetLink(
                                    title = titleAttr.ifBlank { "选项" },
                                    href = resolveUrl(baseUrl, href),
                                    count = count,
                                    isActive = isActive
                                )
                            )
                        }
                    }
                }
                "entry" -> {
                    var entryId = ""
                    var entryTitle = ""
                    val entryAuthors = LinkedHashSet<String>()
                    val entryTags = LinkedHashSet<String>()
                    var updatedRaw = ""
                    var publishedRaw = ""
                    var entrySummary = ""
                    var coverUrl: String? = null
                    var thumbUrl: String? = null
                    var subsectionUrl: String? = null
                    var acquisitionUrl: String? = null
                    var acquisitionMime: String? = null
                    var acquisitionPriority = -1
                    var acquisitionSizeBytes = 0L
                    var itemCount: Int? = null
                    val entryChildren = el.childNodes
                    for (j in 0 until entryChildren.length) {
                        val c = entryChildren.item(j)
                        if (c.nodeType != Node.ELEMENT_NODE) continue
                        val ce = c as Element
                        when (ce.tagName.substringAfterLast(':').lowercase()) {
                            "id" -> entryId = ce.textContent.trim()
                            "title" -> entryTitle = ce.textContent.trim()
                            "summary", "content" -> if (entrySummary.isEmpty()) entrySummary = ce.textContent.trim()
                            "updated" -> updatedRaw = ce.textContent.trim()
                            "published", "issued" -> publishedRaw = ce.textContent.trim()
                            "category" -> {
                                val label = ce.getAttribute("label").trim()
                                val term = ce.getAttribute("term").trim()
                                val tagVal = label.ifBlank { term }
                                if (tagVal.isNotBlank()) entryTags.add(tagVal)
                            }
                            "author" -> {
                                val names = ce.getElementsByTagName("name")
                                for (k in 0 until names.length) {
                                    val nameText = names.item(k).textContent.trim()
                                    if (nameText.isNotBlank()) entryAuthors.add(nameText)
                                }
                            }
                            "link" -> {
                                val rel = ce.getAttribute("rel")
                                val href = ce.getAttribute("href")
                                val type = ce.getAttribute("type")
                                val lenAttr = ce.getAttribute("length").toLongOrNull() ?: 0L
                                val thrCount = getDomAttrLocal(ce, "count")?.toIntOrNull()
                                if (href.isBlank()) continue
                                val resolved = resolveUrl(baseUrl, href)
                                when {
                                    rel.contains("acquisition", ignoreCase = true) -> {
                                        val prio = mimePriority(type, href, hasAcquisitionRel = true)
                                        if (acquisitionUrl == null || prio > acquisitionPriority) {
                                            acquisitionUrl = resolved
                                            acquisitionMime = type.ifBlank { null }
                                            acquisitionPriority = prio
                                            if (lenAttr > 0L) acquisitionSizeBytes = lenAttr
                                        } else if (acquisitionSizeBytes <= 0L && lenAttr > 0L) {
                                            acquisitionSizeBytes = lenAttr
                                        }
                                    }
                                    rel == "http://opds-spec.org/image" || rel == "image" -> coverUrl = resolved
                                    rel == "http://opds-spec.org/image/thumbnail" || rel == "thumbnail" -> thumbUrl = resolved
                                    rel == "subsection" ||
                                        rel == "http://opds-spec.org/crawlable" ||
                                        (type.contains("atom+xml", ignoreCase = true) &&
                                            !rel.equals("self", ignoreCase = true) &&
                                            !rel.equals("alternate", ignoreCase = true) &&
                                            !rel.contains("facet", ignoreCase = true)) -> {
                                        if (subsectionUrl == null) {
                                            subsectionUrl = resolved
                                            if (thrCount != null) itemCount = thrCount
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val id = entryId.ifBlank { subsectionUrl ?: acquisitionUrl ?: entryTitle }
                    val updatedMs = parseIsoTimestampMs(publishedRaw.ifBlank { updatedRaw })
                        .takeIf { it > 0L } ?: parseIsoTimestampMs(updatedRaw)
                    val entry = OpdsEntry(
                        id = id,
                        title = entryTitle.ifBlank { "未命名条目" },
                        author = entryAuthors.joinToString(", "),
                        summary = entrySummary,
                        tags = entryTags.toList(),
                        sizeBytes = acquisitionSizeBytes,
                        updatedEpochMs = updatedMs,
                        itemCount = itemCount,
                        coverUrl = coverUrl ?: thumbUrl,
                        thumbnailUrl = thumbUrl ?: coverUrl,
                        subsectionUrl = subsectionUrl,
                        acquisitionUrl = acquisitionUrl,
                        acquisitionMime = acquisitionMime,
                        isAcquisitionBook = acquisitionUrl != null
                    )
                    if (entry.isAcquisitionBook) {
                        publications.add(entry)
                    } else {
                        subsections.add(entry)
                    }
                }
            }
        }
        val combinedEntries = subsections + publications
        return OpdsFeed(
            title = feedTitle,
            subtitle = feedSubtitle,
            feedUrl = baseUrl,
            isOpds2 = false,
            entries = combinedEntries,
            subsections = subsections,
            publications = publications,
            startUrl = startUrl,
            upUrl = upUrl,
            prevPageUrl = prevPageUrl,
            nextPageUrl = nextPageUrl,
            searchUrlTemplate = searchUrl,
            facets = facetMap.entries.map { (g, links) -> OpdsFacetGroup(g, links) }
        )
    }

    private fun getDomAttrLocal(el: Element, localName: String): String? {
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val item = attrs.item(i)
            val name = item.nodeName ?: continue
            if (name == localName || name.substringAfterLast(':') == localName) {
                return item.nodeValue
            }
        }
        return null
    }

    internal fun parseOpds2Json(
        baseUrl: String,
        jsonText: String,
        contentType: String = ""
    ): OpdsFeed {
        val root = opdsJson.parseToJsonElement(jsonText).asObj()
            ?: return OpdsFeed(title = "OPDS 2.0 目录", entries = emptyList(), feedUrl = baseUrl, isOpds2 = true)
        val metadata = root["metadata"].asObj()
        val title = readLocalizedText(metadata?.get("title")).ifBlank { "OPDS 2.0 目录" }
        val subtitle = readLocalizedText(metadata?.get("subtitle"))
            .ifBlank { readLocalizedText(metadata?.get("description")) }

        // 1. Catalog Navigation items (kept strictly partitioned from publications/groups)
        val navigationItems = mutableListOf<OpdsEntry>()
        root["navigation"].asArr()?.let { navArr ->
            parseOpds2NavigationArray(baseUrl, navArr, groupTitle = "", outEntries = navigationItems)
        }

        // 2. Direct root publications
        val rawDirectPublications = mutableListOf<OpdsEntry>()
        root["publications"].asArr()?.let { pubsArr ->
            parseOpds2PublicationsArray(baseUrl, pubsArr, groupTitle = "", outEntries = rawDirectPublications)
        }

        // 3. Groups (Komga / Kavita / OPDS 2.0 shelves kept strictly partitioned into OpdsSectionGroup)
        val rawGroups = mutableListOf<OpdsSectionGroup>()
        root["groups"].asArr()?.let { groupsArr ->
            parseOpds2GroupsArray(baseUrl, groupsArr, rawGroups)
        }

        // 4. Facets
        val facets = parseOpds2Facets(baseUrl, root["facets"].asArr())

        // 5. Root links (start, up, prev, next, search) — reject self-referential URLs
        val normalizedSelf = normalizeCrawlUrl(baseUrl)
        var startUrl: String? = null
        var upUrl: String? = null
        var prevUrl: String? = null
        var nextUrl: String? = null
        var searchTemplate: String? = null
        var hasPublicationSelfLink = false
        root["links"].asArr()?.forEach { linkEl ->
            val l = linkEl.asObj() ?: return@forEach
            val href = l.str("href")
            if (href.isBlank()) return@forEach
            val rels = readRels(l["rel"])
            val type = l.str("type")
            val templated = l.bool("templated")
            if (rels.any { it.equals("self", ignoreCase = true) } &&
                (type.contains("opds-publication+json", ignoreCase = true) ||
                    type.contains("webpub+json", ignoreCase = true))
            ) {
                hasPublicationSelfLink = true
            }
            when {
                rels.any { it.equals("start", ignoreCase = true) } -> {
                    val resolved = resolveUrl(baseUrl, href)
                    if (normalizeCrawlUrl(resolved) != normalizedSelf) startUrl = resolved
                }
                rels.any { it.equals("up", ignoreCase = true) } -> {
                    val resolved = resolveUrl(baseUrl, href)
                    if (normalizeCrawlUrl(resolved) != normalizedSelf) upUrl = resolved
                }
                rels.any { it.equals("previous", ignoreCase = true) || it.equals("prev", ignoreCase = true) } -> {
                    val resolved = resolveUrl(baseUrl, href)
                    if (normalizeCrawlUrl(resolved) != normalizedSelf) prevUrl = resolved
                }
                rels.any { it.equals("next", ignoreCase = true) } -> {
                    val resolved = resolveUrl(baseUrl, href)
                    if (normalizeCrawlUrl(resolved) != normalizedSelf) nextUrl = resolved
                }
                rels.any { it.equals("search", ignoreCase = true) } -> {
                    if (searchTemplate == null || templated || href.contains('{') || type.contains("opds", ignoreCase = true)) {
                        searchTemplate = resolveTemplateUrl(baseUrl, href)
                    }
                }
            }
        }

        // 6. Single-publication manifest fallback ONLY when explicitly opds-publication+json / webpub+json
        //    or contains readingOrder AND has NO navigationItems (never trigger solely on links)
        val isSinglePublicationPayload = contentType.contains("opds-publication+json", ignoreCase = true) ||
            contentType.contains("webpub+json", ignoreCase = true) ||
            root.containsKey("readingOrder") ||
            hasPublicationSelfLink
        if (rawDirectPublications.isEmpty() && rawGroups.isEmpty() &&
            navigationItems.isEmpty() && isSinglePublicationPayload
        ) {
            parseOpds2Publication(baseUrl, root, index = 0, groupTitle = "")?.let { singlePub ->
                if (singlePub.isAcquisitionBook) {
                    rawDirectPublications.add(singlePub)
                }
            }
        }

        // 7. Deduplicate publications within groups & direct publications while recording all group memberships
        val groupNamesByPubKey = LinkedHashMap<String, LinkedHashSet<String>>()
        rawGroups.forEach { group ->
            group.publications.forEach { pub ->
                val key = dedupBookKey(pub)
                if (key.isNotBlank() && group.title.isNotBlank()) {
                    groupNamesByPubKey.getOrPut(key) { LinkedHashSet() }.add(group.title)
                }
            }
        }

        val sectionGroups = rawGroups.map { group ->
            val dedupPubs = LinkedHashMap<String, OpdsEntry>()
            group.publications.forEach { pub ->
                val key = dedupBookKey(pub)
                val memberships = groupNamesByPubKey[key]?.toList().orEmpty()
                    .ifEmpty { listOfNotNull(group.title.takeIf { it.isNotBlank() }) }
                val enriched = pub.copy(
                    groupTitle = pub.groupTitle.ifBlank { group.title },
                    groupTitles = memberships
                )
                if (!dedupPubs.containsKey(key)) {
                    dedupPubs[key] = enriched
                }
            }
            group.copy(publications = dedupPubs.values.toList())
        }

        val groupBookKeys = sectionGroups.flatMapTo(HashSet()) { grp ->
            grp.publications.map { dedupBookKey(it) }
        }
        val directPubMap = LinkedHashMap<String, OpdsEntry>()
        rawDirectPublications.forEach { pub ->
            val key = dedupBookKey(pub)
            if (key !in groupBookKeys && !directPubMap.containsKey(key)) {
                directPubMap[key] = pub
            }
        }
        val directPublications = directPubMap.values.toList()

        // 8. Keep entries ONLY for pure-navigation feeds (never containing any publications)
        val isPureNavOnly = directPublications.isEmpty() && sectionGroups.isEmpty() && navigationItems.isNotEmpty()
        val pureNavSubsections = if (isPureNavOnly) navigationItems.filter { !it.isAcquisitionBook } else emptyList()

        return OpdsFeed(
            title = title,
            subtitle = subtitle,
            feedUrl = baseUrl,
            isOpds2 = true,
            entries = pureNavSubsections,
            navigationItems = navigationItems,
            subsections = pureNavSubsections,
            publications = directPublications,
            groups = sectionGroups,
            startUrl = startUrl,
            upUrl = upUrl,
            prevPageUrl = prevUrl,
            nextPageUrl = nextUrl,
            searchUrlTemplate = searchTemplate,
            facets = facets
        )
    }

    private fun parseOpds2GroupsArray(
        baseUrl: String,
        groupsArr: JsonArray,
        outGroups: MutableList<OpdsSectionGroup>
    ) {
        val normalizedSelf = normalizeCrawlUrl(baseUrl)
        groupsArr.forEachIndexed { gIdx, groupEl ->
            val groupObj = groupEl.asObj() ?: return@forEachIndexed
            val gMeta = groupObj["metadata"].asObj()
            val gTitle = readLocalizedText(gMeta?.get("title")).ifBlank { "分组 ${gIdx + 1}" }
            val numberOfItems = gMeta?.get("numberOfItems")?.asPrim()?.intOrNull

            val groupNavs = mutableListOf<OpdsEntry>()
            groupObj["navigation"].asArr()?.let { navArr ->
                parseOpds2NavigationArray(baseUrl, navArr, groupTitle = gTitle, outEntries = groupNavs)
            }

            val groupPubs = mutableListOf<OpdsEntry>()
            groupObj["publications"].asArr()?.let { pubsArr ->
                parseOpds2PublicationsArray(baseUrl, pubsArr, groupTitle = gTitle, outEntries = groupPubs)
            }

            var groupMoreHref: String? = null
            var groupNextHref: String? = null
            groupObj["links"].asArr()?.forEach { linkEl ->
                val l = linkEl.asObj() ?: return@forEach
                val href = l.str("href")
                if (href.isBlank()) return@forEach
                val rels = readRels(l["rel"])
                val type = l.str("type")
                val resolved = resolveUrl(baseUrl, href)
                if (normalizeCrawlUrl(resolved) == normalizedSelf) return@forEach

                if (rels.any { it.equals("next", ignoreCase = true) }) {
                    if (groupNextHref == null) groupNextHref = resolved
                    return@forEach
                }
                val isPaginationAuxiliary = rels.any {
                    it.equals("previous", ignoreCase = true) ||
                        it.equals("prev", ignoreCase = true) ||
                        it.equals("first", ignoreCase = true) ||
                        it.equals("last", ignoreCase = true)
                }
                if (isPaginationAuxiliary) return@forEach

                val isGroupFeedLink = rels.any {
                    it.equals("self", ignoreCase = true) ||
                        it.contains("subsection", ignoreCase = true) ||
                        it.equals("alternate", ignoreCase = true) ||
                        it.equals("collection", ignoreCase = true)
                } || type.contains("opds+json", ignoreCase = true)
                if (isGroupFeedLink && groupMoreHref == null) {
                    groupMoreHref = resolved
                }
            }

            if (groupNavs.isNotEmpty() || groupPubs.isNotEmpty() ||
                !groupMoreHref.isNullOrBlank() || !groupNextHref.isNullOrBlank()
            ) {
                outGroups.add(
                    OpdsSectionGroup(
                        id = "group_${gIdx}_${groupMoreHref ?: groupNextHref ?: gTitle}",
                        title = gTitle,
                        itemCount = numberOfItems,
                        moreUrl = groupMoreHref,
                        nextPageUrl = groupNextHref,
                        navigationItems = groupNavs,
                        publications = groupPubs
                    )
                )
            }
        }
    }

    private fun parseOpds2NavigationArray(
        baseUrl: String,
        navArr: JsonArray,
        groupTitle: String,
        outEntries: MutableList<OpdsEntry>
    ) {
        val normalizedSelf = normalizeCrawlUrl(baseUrl)
        navArr.forEachIndexed { i, navEl ->
            val obj = navEl.asObj() ?: return@forEachIndexed
            val rawHref = obj.str("href")
            val itemTitle = readLocalizedText(obj["title"]).ifBlank { "分类 ${i + 1}" }
            val type = obj.str("type")
            val rels = readRels(obj["rel"])
            val propsObj = obj["properties"].asObj()
            val propsCount = propsObj?.get("numberOfItems")?.asPrim()?.intOrNull
            val childEntries = mutableListOf<OpdsEntry>()
            obj["children"].asArr()?.let { childArr ->
                parseOpds2NavigationArray(
                    baseUrl = baseUrl,
                    navArr = childArr,
                    groupTitle = itemTitle,
                    outEntries = childEntries
                )
            }
            val summaryText = when {
                propsCount != null -> "包含 $propsCount 项"
                childEntries.isNotEmpty() -> "包含 ${childEntries.size} 个子目录"
                else -> ""
            }

            if (rawHref.isNotBlank() || childEntries.isNotEmpty()) {
                val resolved = if (rawHref.isNotBlank()) resolveUrl(baseUrl, rawHref) else ""
                val isSelfTarget = resolved.isNotBlank() && normalizeCrawlUrl(resolved) == normalizedSelf
                val effectiveResolved = if (isSelfTarget) "" else resolved
                val isAcquisition = effectiveResolved.isNotBlank() &&
                    (rels.any { it.contains("acquisition", ignoreCase = true) } || isArchiveMimeType(type))
                var coverUrl: String? = null
                var thumbUrl: String? = null
                obj["images"].asArr()?.forEach { imgEl ->
                    val img = imgEl.asObj() ?: return@forEach
                    val href = img.str("href")
                    if (href.isBlank()) return@forEach
                    val resolvedImg = resolveUrl(baseUrl, href)
                    val width = img["width"]?.asPrim()?.intOrNull ?: 0
                    val imgRels = readRels(img["rel"])
                    if (imgRels.any { it.contains("thumbnail", ignoreCase = true) } || width in 1..420) {
                        if (thumbUrl == null) thumbUrl = resolvedImg
                    } else {
                        if (coverUrl == null) coverUrl = resolvedImg
                    }
                }
                obj["links"].asArr()?.forEach { linkEl ->
                    val l = linkEl.asObj() ?: return@forEach
                    val href = l.str("href")
                    if (href.isBlank()) return@forEach
                    val linkRels = readRels(l["rel"])
                    val linkType = l.str("type")
                    val resolvedImg = resolveUrl(baseUrl, href)
                    when {
                        linkRels.any { it.contains("thumbnail", ignoreCase = true) } -> {
                            if (thumbUrl == null) thumbUrl = resolvedImg
                        }
                        linkRels.any { it.contains("image", ignoreCase = true) } ||
                            linkType.startsWith("image/", ignoreCase = true) -> {
                            if (coverUrl == null) coverUrl = resolvedImg
                        }
                    }
                }
                val finalCover = coverUrl ?: thumbUrl
                val finalThumb = thumbUrl ?: coverUrl
                if (effectiveResolved.isNotBlank() || childEntries.isNotEmpty()) {
                    outEntries.add(
                        OpdsEntry(
                            id = "nav_${effectiveResolved.ifBlank { itemTitle }}_$i",
                            title = itemTitle,
                            summary = summaryText,
                            groupTitle = groupTitle,
                            groupTitles = listOfNotNull(groupTitle.takeIf { it.isNotBlank() }),
                            itemCount = propsCount,
                            coverUrl = finalCover,
                            thumbnailUrl = finalThumb,
                            subsectionUrl = if (isAcquisition || effectiveResolved.isBlank()) null else effectiveResolved,
                            acquisitionUrl = if (isAcquisition) effectiveResolved else null,
                            acquisitionMime = if (isAcquisition) type else null,
                            isAcquisitionBook = isAcquisition,
                            children = childEntries
                        )
                    )
                }
            }
        }
    }

    private fun parseOpds2PublicationsArray(
        baseUrl: String,
        pubsArr: JsonArray,
        groupTitle: String,
        outEntries: MutableList<OpdsEntry>
    ) {
        pubsArr.forEachIndexed { i, pubEl ->
            val pubObj = pubEl.asObj() ?: return@forEachIndexed
            parseOpds2Publication(baseUrl, pubObj, i, groupTitle)?.let { outEntries.add(it) }
        }
    }

    private fun parseOpds2Publication(
        baseUrl: String,
        pub: JsonObject,
        index: Int,
        groupTitle: String
    ): OpdsEntry? {
        val normalizedSelf = normalizeCrawlUrl(baseUrl)
        val pubMeta = pub["metadata"].asObj()
        val pubTitle = readLocalizedText(pubMeta?.get("title")).ifBlank { "未知作品" }
        val pubId = pubMeta?.str("identifier").orEmpty().ifBlank { "$pubTitle-$index" }
        val author = readContributorsText(pubMeta?.get("author"))
            .ifBlank { readContributorsText(pubMeta?.get("artist")) }
            .ifBlank { readContributorsText(pubMeta?.get("penciller")) }
            .ifBlank { readContributorsText(pubMeta?.get("illustrator")) }
            .ifBlank { readContributorsText(pubMeta?.get("contributor")) }
        val belongsToSeries = pubMeta?.get("belongsTo")?.asObj()?.get("series")?.let { sEl ->
            when (sEl) {
                is JsonObject -> readLocalizedText(sEl["name"])
                is JsonArray -> sEl.firstOrNull()?.asObj()?.let { readLocalizedText(it["name"]) }.orEmpty()
                else -> ""
            }
        }.orEmpty()
        val summary = readLocalizedText(pubMeta?.get("description"))
            .ifBlank { readLocalizedText(pubMeta?.get("subtitle")) }
            .ifBlank { belongsToSeries }
        val tags = readSubjectsList(pubMeta?.get("subject"))
        val pageCount = pubMeta?.get("numberOfPages")?.asPrim()?.intOrNull ?: 0
        val updatedEpochMs = parseIsoTimestampMs(
            pubMeta?.str("published").orEmpty().ifBlank { pubMeta?.str("modified").orEmpty() }
        ).takeIf { it > 0L } ?: parseIsoTimestampMs(pubMeta?.str("modified").orEmpty())

        var coverUrl: String? = null
        var thumbUrl: String? = null
        pub["images"].asArr()?.forEach { imgEl ->
            val img = imgEl.asObj() ?: return@forEach
            val href = img.str("href")
            if (href.isBlank()) return@forEach
            val resolved = resolveUrl(baseUrl, href)
            val width = img["width"]?.asPrim()?.intOrNull ?: 0
            val imgRels = readRels(img["rel"])
            if (imgRels.any { it.contains("thumbnail", ignoreCase = true) } || width in 1..420) {
                if (thumbUrl == null) thumbUrl = resolved
            } else {
                if (coverUrl == null) coverUrl = resolved
            }
        }

        var acqUrl: String? = null
        var acqMime: String? = null
        var acqPriority = -1
        var acqSizeBytes = 0L
        var subsectionUrl: String? = null
        var pubManifestUrl: String? = null

        pub["links"].asArr()?.forEach { linkEl ->
            val l = linkEl.asObj() ?: return@forEach
            val href = l.str("href")
            if (href.isBlank()) return@forEach
            val templated = l.bool("templated")
            val rels = readRels(l["rel"])
            val type = l.str("type")

            if (templated || rels.any { it.contains("opds-pse", ignoreCase = true) } || href.contains('{')) {
                return@forEach
            }

            val resolved = resolveUrl(baseUrl, href)

            if (rels.any { it.contains("thumbnail", ignoreCase = true) }) {
                if (thumbUrl == null) thumbUrl = resolved
                return@forEach
            }
            if (rels.any { it.contains("image", ignoreCase = true) } || type.startsWith("image/", ignoreCase = true)) {
                if (coverUrl == null) coverUrl = resolved
                return@forEach
            }

            val hasAcquisitionRel = rels.any { it.contains("acquisition", ignoreCase = true) }
            val isIndirectManifest = type.contains("opds-publication+json", ignoreCase = true) ||
                type.contains("webpub+json", ignoreCase = true)
            if (isIndirectManifest) {
                if (pubManifestUrl == null || hasAcquisitionRel) {
                    pubManifestUrl = resolved
                }
                return@forEach
            }

            val isArchiveMime = isArchiveMimeType(type) || isArchivePathHint(href)
            if (hasAcquisitionRel || isArchiveMime) {
                val priority = mimePriority(type, href, hasAcquisitionRel)
                val linkSize = l["length"]?.asPrim()?.longOrNull
                    ?: l["properties"].asObj()?.get("size")?.asPrim()?.longOrNull
                    ?: l["properties"].asObj()?.get("contentLength")?.asPrim()?.longOrNull
                    ?: 0L
                if (acqUrl == null || priority > acqPriority) {
                    acqUrl = resolved
                    acqMime = type.ifBlank { null }
                    acqPriority = priority
                    if (linkSize > 0L) acqSizeBytes = linkSize
                } else if (acqSizeBytes <= 0L && linkSize > 0L) {
                    acqSizeBytes = linkSize
                }
                return@forEach
            }

            if (
                type.contains("opds+json", ignoreCase = true) ||
                type.contains("atom+xml", ignoreCase = true) ||
                rels.any {
                    it.contains("subsection", ignoreCase = true) ||
                        it.equals("alternate", ignoreCase = true)
                }
            ) {
                if (subsectionUrl == null && normalizeCrawlUrl(resolved) != normalizedSelf) {
                    subsectionUrl = resolved
                }
            }
        }

        val finalCover = coverUrl ?: thumbUrl
        val finalThumb = thumbUrl ?: coverUrl
        val isIndirectBook = acqUrl == null && pubManifestUrl != null

        return OpdsEntry(
            id = pubId,
            title = pubTitle,
            author = author,
            summary = summary,
            groupTitle = groupTitle,
            groupTitles = listOfNotNull(groupTitle.takeIf { it.isNotBlank() }),
            tags = tags,
            sizeBytes = acqSizeBytes,
            updatedEpochMs = updatedEpochMs,
            pageCount = pageCount,
            coverUrl = finalCover,
            thumbnailUrl = finalThumb,
            subsectionUrl = if (acqUrl == null && !isIndirectBook) subsectionUrl else null,
            acquisitionUrl = acqUrl ?: pubManifestUrl,
            acquisitionMime = acqMime,
            isAcquisitionBook = acqUrl != null || isIndirectBook,
            publicationManifestUrl = if (isIndirectBook) pubManifestUrl else null
        )
    }

    private fun parseOpds2Facets(baseUrl: String, facetsArr: JsonArray?): List<OpdsFacetGroup> {
        if (facetsArr == null) return emptyList()
        return buildList {
            facetsArr.forEach { facetEl ->
                val fObj = facetEl.asObj() ?: return@forEach
                val groupTitle = readLocalizedText(fObj["metadata"].asObj()?.get("title"))
                    .ifBlank { "筛选" }
                val facetLinks = buildList {
                    fObj["links"].asArr()?.forEach { lEl ->
                        val lObj = lEl.asObj() ?: return@forEach
                        val href = lObj.str("href")
                        if (href.isBlank()) return@forEach
                        val resolved = resolveUrl(baseUrl, href)
                        val linkTitle = readLocalizedText(lObj["title"]).ifBlank { "选项" }
                        val rels = readRels(lObj["rel"])
                        val count = lObj["properties"].asObj()?.get("numberOfItems")?.asPrim()?.intOrNull
                        add(
                            OpdsFacetLink(
                                title = linkTitle,
                                href = resolved,
                                count = count,
                                isActive = rels.any { it.equals("self", ignoreCase = true) }
                            )
                        )
                    }
                }
                if (facetLinks.isNotEmpty()) {
                    add(OpdsFacetGroup(title = groupTitle, links = facetLinks))
                }
            }
        }
    }

    private fun mimePriority(type: String, href: String, hasAcquisitionRel: Boolean): Int {
        val lowerType = type.lowercase()
        val lowerHref = href.substringBefore('?').substringBefore('#').lowercase()
        return when {
            lowerType.contains("cbz") || lowerType.contains("zip") || lowerHref.endsWith(".cbz") || lowerHref.endsWith(".zip") -> 4
            lowerType.contains("cbr") || lowerType.contains("rar") || lowerHref.endsWith(".cbr") || lowerHref.endsWith(".rar") -> 3
            lowerType.contains("cb7") || lowerType.contains("7z") || lowerHref.endsWith(".cb7") || lowerHref.endsWith(".7z") -> 3
            lowerType.contains("pdf") || lowerHref.endsWith(".pdf") -> 2
            hasAcquisitionRel -> 1
            else -> 0
        }
    }

    private fun isArchiveMimeType(mime: String): Boolean {
        if (mime.isBlank()) return false
        val lower = mime.lowercase()
        if (lower.contains("opds+json") || lower.contains("opds-publication+json") ||
            lower.contains("atom+xml") || lower.contains("text/html") ||
            lower.startsWith("image/")
        ) {
            return false
        }
        return lower.contains("cbz") ||
            lower.contains("cbr") ||
            lower.contains("cb7") ||
            lower.contains("zip") ||
            lower.contains("rar") ||
            lower.contains("7z") ||
            lower.contains("pdf") ||
            lower.contains("comicbook") ||
            lower.contains("octet-stream")
    }

    private fun isArchivePathHint(href: String): Boolean {
        val clean = href.substringBefore('?').substringBefore('#').lowercase()
        return clean.endsWith(".cbz") || clean.endsWith(".zip") ||
            clean.endsWith(".cbr") || clean.endsWith(".rar") ||
            clean.endsWith(".cb7") || clean.endsWith(".7z") ||
            clean.endsWith(".pdf")
    }

    private fun readRels(relElement: JsonElement?): Set<String> {
        return when (relElement) {
            is JsonPrimitive -> relElement.contentOrNull?.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet()
            is JsonArray -> relElement.mapNotNull { it.asPrim()?.contentOrNull?.takeIf { s -> s.isNotBlank() } }.toSet()
            else -> emptySet()
        }
    }

    private fun readLocalizedText(element: JsonElement?): String {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull?.trim().orEmpty()
            is JsonObject -> {
                element["zh-CN"]?.asPrim()?.contentOrNull
                    ?: element["zh"]?.asPrim()?.contentOrNull
                    ?: element["en"]?.asPrim()?.contentOrNull
                    ?: element["ja"]?.asPrim()?.contentOrNull
                    ?: element.values.firstNotNullOfOrNull { it.asPrim()?.contentOrNull?.takeIf { s -> s.isNotBlank() } }
                        .orEmpty()
            }
            else -> ""
        }
    }

    private fun readContributorsText(element: JsonElement?): String {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull?.trim().orEmpty()
            is JsonObject -> readLocalizedText(element["name"])
            is JsonArray -> element.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    is JsonObject -> readLocalizedText(item["name"]).takeIf { it.isNotBlank() }
                    else -> null
                }
            }.distinct().joinToString(", ")
            else -> ""
        }
    }

    private fun readSubjectsList(element: JsonElement?): List<String> {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
            is JsonObject -> readLocalizedText(element["name"]).ifBlank { element.str("code") }
                .takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
            is JsonArray -> element.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    is JsonObject -> readLocalizedText(item["name"]).ifBlank { item.str("code") }
                        .takeIf { it.isNotBlank() }
                    else -> null
                }
            }.distinct()
            else -> emptyList()
        }
    }

    private fun dedupBookKey(entry: OpdsEntry): String =
        (entry.acquisitionUrl ?: entry.publicationManifestUrl ?: entry.id).trim()

    private fun normalizeCrawlUrl(rawUrl: String): String {
        val noHash = rawUrl.trim().substringBefore('#')
        return if (noHash.contains('?')) noHash else noHash.trimEnd('/')
    }

    private fun logRawFeedDiagnostic(url: String, contentType: String, body: String) {
        runCatching {
            val safeUrl = url.replace(Regex("://[^@]+@"), "://***@")
            android.util.Log.d("OpdsClient", "Fetched OPDS url=$safeUrl contentType=$contentType len=${body.length}")
            val trimmed = body.trimStart()
            if (trimmed.startsWith("{") || contentType.contains("json", ignoreCase = true)) {
                val maxChunk = 3000
                val limited = if (body.length > 12000) body.take(12000) + "...(truncated)" else body
                var idx = 0
                var part = 1
                while (idx < limited.length) {
                    val end = minOf(idx + maxChunk, limited.length)
                    android.util.Log.d("OpdsClient", "OPDS_RAW_JSON[$part]: ${limited.substring(idx, end)}")
                    idx = end
                    part++
                }
            }
        }
    }

    private fun resolveUrl(baseUrl: String, href: String): String {
        if (href.isBlank()) return baseUrl
        val trimmed = href.trim()
        return runCatching {
            val encodedHref = trimmed.map { ch ->
                when {
                    ch == ' ' -> "%20"
                    ch.code > 127 -> URLEncoder.encode(ch.toString(), "UTF-8").replace("+", "%20")
                    else -> ch.toString()
                }
            }.joinToString("")
            URI(baseUrl).resolve(encodedHref).toASCIIString()
        }.getOrElse {
            fallbackResolveUrl(baseUrl, trimmed)
        }
    }

    private fun resolveTemplateUrl(baseUrl: String, href: String): String {
        if (href.isBlank()) return baseUrl
        val trimmed = href.trim()
        if (!trimmed.contains('{') && !trimmed.contains('}')) {
            return resolveUrl(baseUrl, trimmed)
        }
        return fallbackResolveUrl(baseUrl, trimmed)
    }

    private fun fallbackResolveUrl(baseUrl: String, href: String): String {
        if (href.startsWith("http://", ignoreCase = true) || href.startsWith("https://", ignoreCase = true)) {
            return href
        }
        return runCatching {
            val baseUri = URI(baseUrl)
            val origin = buildString {
                append(baseUri.scheme ?: "http").append("://").append(baseUri.authority.orEmpty())
            }
            when {
                href.startsWith("//") -> "${baseUri.scheme ?: "http"}:$href"
                href.startsWith("/") -> "$origin$href"
                href.startsWith("?") -> {
                    val pathPart = baseUrl.substringBefore('?').substringBefore('#')
                    "$pathPart$href"
                }
                else -> {
                    val dirBase = baseUrl.substringBefore('?').substringBefore('#').substringBeforeLast('/')
                    "$dirBase/$href"
                }
            }
        }.getOrDefault(href)
    }

    companion object {
        private val opdsJson = Json { ignoreUnknownKeys = true }

        private val isoPatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd"
        )

        fun parseIsoTimestampMs(raw: String): Long {
            val clean = raw.trim()
            if (clean.isEmpty()) return 0L
            for (pattern in isoPatterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = true
                    }.parse(clean)?.time
                }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
            return 0L
        }

        fun parseFeedForTest(baseUrl: String, contentType: String, body: String): OpdsFeed {
            return OpdsClient().parseFeedPayload(baseUrl, contentType, body)
        }

        fun buildSearchUrl(template: String, query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
            return template
                .replace("{searchTerms}", encoded)
                .replace("{query}", encoded)
                .replace("{q}", encoded)
                .replace(Regex("\\{\\?([a-zA-Z0-9_]+)\\}")) { match ->
                    val param = match.groupValues[1]
                    "?$param=$encoded"
                }
        }

        private const val KOMGA_VIRTUAL_ALL_SERIES_PREFIX = "komga-virtual://all-series|"

        private val KOMGA_KEEP_READING_KEYS = setOf("keep reading", "继续阅读")
        private val KOMGA_ON_DECK_KEYS = setOf("on deck", "待读队列")
        private val KOMGA_ALL_SERIES_KEYS = setOf("all series", "全部系列")
        private val KOMGA_LATEST_SERIES_KEYS = setOf(
            "latest series",
            "recently added series",
            "recently updated series",
            "最新系列"
        )
        private val KOMGA_LATEST_BOOKS_KEYS = setOf(
            "latest books",
            "recently added books",
            "最新书籍"
        )
        private val KOMGA_ALL_LIBRARIES_KEYS = setOf("all libraries", "libraries", "全部书库")
        private val KOMGA_WRAPPER_KEYS = setOf("recommended", "推荐内容", "browse", "浏览书库")

        private val KOMGA_KNOWN_DETECTION_KEYS = KOMGA_KEEP_READING_KEYS +
            KOMGA_ON_DECK_KEYS +
            KOMGA_ALL_SERIES_KEYS +
            KOMGA_LATEST_SERIES_KEYS +
            KOMGA_LATEST_BOOKS_KEYS +
            KOMGA_ALL_LIBRARIES_KEYS +
            setOf("recommended", "browse")

        fun translateKomgaTitle(rawTitle: String): String {
            return when (rawTitle.trim().lowercase(Locale.US)) {
                "keep reading" -> "继续阅读"
                "on deck" -> "待读队列"
                "all series" -> "全部系列"
                "latest series", "recently added series", "recently updated series" -> "最新系列"
                "latest books", "recently added books" -> "最新书籍"
                "all libraries", "libraries" -> "全部书库"
                "collections" -> "合集"
                "read lists", "readlists" -> "阅读列表"
                "all books" -> "全部书籍"
                "recently added" -> "最近添加"
                "recommended" -> "推荐内容"
                "browse" -> "浏览书库"
                else -> rawTitle
            }
        }

        fun extractKomgaOpds2BaseUrl(feedUrl: String): String? {
            val clean = feedUrl.trim().substringBefore('#')
            if (clean.isBlank()) return null
            val v2Match = Regex("(?i)^(.*?/opds/v2)(?:/.*|\\?.*|$)").find(clean)
            if (v2Match != null) {
                return v2Match.groupValues[1].trimEnd('/')
            }
            val noQuery = clean.substringBefore('?')
            if (noQuery.endsWith("/catalog", ignoreCase = true)) {
                return noQuery.substringBeforeLast('/').trimEnd('/')
            }
            return null
        }

        fun isLikelyKomgaCatalog(feed: OpdsFeed): Boolean {
            if (!feed.isOpds2) return false
            if (feed.feedUrl.contains("/opds/v2", ignoreCase = true)) return true
            if (feed.title.contains("komga", ignoreCase = true)) return true

            fun matchesNav(entry: OpdsEntry): Boolean {
                val lower = entry.title.trim().lowercase(Locale.US)
                if (lower in KOMGA_KNOWN_DETECTION_KEYS) return true
                val url = entry.subsectionUrl.orEmpty().lowercase(Locale.US)
                if (url.contains("/opds/v2/recommended") ||
                    url.contains("/opds/v2/libraries") ||
                    url.contains("/opds/v2/series") ||
                    url.contains("/opds/v2/books/")
                ) {
                    return true
                }
                return entry.children.any(::matchesNav)
            }

            if (feed.navigationItems.any(::matchesNav)) return true
            if (feed.groups.any { it.title.trim().lowercase(Locale.US) in KOMGA_KNOWN_DETECTION_KEYS }) {
                return true
            }
            return false
        }

        private fun normalizeStaticUrl(rawUrl: String): String {
            val noHash = rawUrl.trim().substringBefore('#')
            return if (noHash.contains('?')) noHash else noHash.trimEnd('/')
        }

        private fun hasKomgaGroup(feed: OpdsFeed, keys: Set<String>): Boolean {
            return feed.groups.any { g ->
                g.title.trim().lowercase(Locale.US) in keys ||
                    g.moreUrl.orEmpty().lowercase(Locale.US).let { url ->
                        (keys === KOMGA_KEEP_READING_KEYS && url.contains("/keep-reading")) ||
                            (keys === KOMGA_ON_DECK_KEYS && url.contains("/on-deck"))
                    }
            }
        }

        private fun hasKomgaNavigationOrGroup(
            feeds: List<OpdsFeed>,
            titleKeys: Set<String>,
            urlSuffixes: Array<String>
        ): Boolean {
            fun matchesNav(entry: OpdsEntry): Boolean {
                if (!entry.subsectionUrl.isNullOrBlank()) {
                    val lower = entry.title.trim().lowercase(Locale.US)
                    val path = entry.subsectionUrl.substringBefore('?').trimEnd('/').lowercase(Locale.US)
                    if (lower in titleKeys || urlSuffixes.any { path.endsWith(it) }) return true
                }
                return entry.children.any(::matchesNav)
            }
            return feeds.any { f ->
                f.navigationItems.any(::matchesNav) || f.groups.any { g ->
                    val lower = g.title.trim().lowercase(Locale.US)
                    val path = (g.moreUrl ?: g.nextPageUrl).orEmpty().substringBefore('?').trimEnd('/').lowercase(Locale.US)
                    (lower in titleKeys || urlSuffixes.any { path.endsWith(it) }) &&
                        !(g.moreUrl ?: g.nextPageUrl).isNullOrBlank()
                }
            }
        }

        private fun findKomgaRecommendedUrl(feed: OpdsFeed): String? {
            return feed.navigationItems.firstOrNull { nav ->
                nav.title.trim().lowercase(Locale.US) == "recommended" ||
                    nav.subsectionUrl.orEmpty().lowercase(Locale.US).endsWith("/recommended")
            }?.subsectionUrl
        }

        private fun findKomgaBrowseUrl(feed: OpdsFeed): String? {
            return feed.navigationItems.firstOrNull { nav ->
                nav.title.trim().lowercase(Locale.US) == "browse" ||
                    nav.subsectionUrl.orEmpty().substringBefore('?').trimEnd('/').lowercase(Locale.US).endsWith("/libraries")
            }?.subsectionUrl
        }

        fun adaptKomgaOpds2RootFeed(
            rootFeed: OpdsFeed,
            recommendedFeed: OpdsFeed? = null,
            browseFeed: OpdsFeed? = null,
            keepReadingFeed: OpdsFeed? = null,
            onDeckFeed: OpdsFeed? = null,
            resolvedAllSeriesUrl: String? = null
        ): OpdsFeed {
            if (!rootFeed.isOpds2) return rootFeed

            val resolvedRootUrl = rootFeed.feedUrl
            val v2Base = extractKomgaOpds2BaseUrl(resolvedRootUrl)
                ?: recommendedFeed?.feedUrl?.let(::extractKomgaOpds2BaseUrl)
                ?: browseFeed?.feedUrl?.let(::extractKomgaOpds2BaseUrl)
                ?: keepReadingFeed?.feedUrl?.let(::extractKomgaOpds2BaseUrl)
                ?: onDeckFeed?.feedUrl?.let(::extractKomgaOpds2BaseUrl)

            val allNavCandidates = mutableListOf<OpdsEntry>()
            fun collectNavTree(entries: List<OpdsEntry>) {
                entries.forEach { e ->
                    allNavCandidates.add(e)
                    if (e.children.isNotEmpty()) collectNavTree(e.children)
                }
            }
            collectNavTree(rootFeed.navigationItems)
            if (recommendedFeed != null) collectNavTree(recommendedFeed.navigationItems)
            if (browseFeed != null) collectNavTree(browseFeed.navigationItems)

            val allGroups = buildList {
                addAll(rootFeed.groups)
                if (recommendedFeed != null) addAll(recommendedFeed.groups)
                if (browseFeed != null) addAll(browseFeed.groups)
            }

            fun findCandidate(titleKeys: Set<String>, vararg urlPathSuffixes: String): OpdsEntry? {
                allNavCandidates.firstOrNull { e ->
                    !e.subsectionUrl.isNullOrBlank() &&
                        e.title.trim().lowercase(Locale.US) in titleKeys
                }?.let { return it }

                allNavCandidates.firstOrNull { e ->
                    val path = e.subsectionUrl.orEmpty().substringBefore('?').trimEnd('/').lowercase(Locale.US)
                    urlPathSuffixes.any { suffix -> path.endsWith(suffix) }
                }?.let { return it }

                allGroups.firstOrNull { g ->
                    val titleMatch = g.title.trim().lowercase(Locale.US) in titleKeys
                    val url = (g.moreUrl ?: g.nextPageUrl).orEmpty()
                    val path = url.substringBefore('?').trimEnd('/').lowercase(Locale.US)
                    url.isNotBlank() && (titleMatch || urlPathSuffixes.any { suffix -> path.endsWith(suffix) })
                }?.let { g ->
                    val href = g.moreUrl ?: g.nextPageUrl
                    if (!href.isNullOrBlank()) {
                        return OpdsEntry(
                            id = "grp_link_${g.id}",
                            title = g.title,
                            itemCount = g.itemCount,
                            subsectionUrl = href
                        )
                    }
                }
                return null
            }

            val allSeriesCand = findCandidate(KOMGA_ALL_SERIES_KEYS, "/libraries/series", "/opds/v2/series")
            val latestSeriesCand = findCandidate(KOMGA_LATEST_SERIES_KEYS, "/libraries/series/latest", "/opds/v2/series/latest")
            val latestBooksCand = findCandidate(KOMGA_LATEST_BOOKS_KEYS, "/libraries/books/latest", "/opds/v2/books/latest")
            val allLibrariesCand = findCandidate(KOMGA_ALL_LIBRARIES_KEYS, "/opds/v2/libraries")
                ?: allNavCandidates.firstOrNull { e ->
                    e.title.trim().lowercase(Locale.US) == "browse" &&
                        e.subsectionUrl.orEmpty().substringBefore('?').trimEnd('/').lowercase(Locale.US).endsWith("/libraries")
                }

            val menuEntries = buildList {
                val allSeriesUrl = allSeriesCand?.subsectionUrl
                    ?: resolvedAllSeriesUrl
                    ?: v2Base?.let { "$it/libraries/series" }
                if (!allSeriesUrl.isNullOrBlank()) {
                    add(
                        OpdsEntry(
                            id = "komga_menu_all_series",
                            title = "全部系列",
                            summary = "浏览漫库中的全部漫画系列",
                            itemCount = allSeriesCand?.itemCount,
                            subsectionUrl = allSeriesUrl,
                            navRole = "all_series"
                        )
                    )
                }

                val latestSeriesUrl = latestSeriesCand?.subsectionUrl
                    ?: v2Base?.let { "$it/libraries/series/latest" }
                if (!latestSeriesUrl.isNullOrBlank()) {
                    add(
                        OpdsEntry(
                            id = "komga_menu_latest_series",
                            title = "最新系列",
                            summary = "查看最近更新或新增的漫画系列",
                            itemCount = latestSeriesCand?.itemCount,
                            subsectionUrl = latestSeriesUrl,
                            navRole = "latest_series"
                        )
                    )
                }

                val latestBooksUrl = latestBooksCand?.subsectionUrl
                    ?: v2Base?.let { "$it/libraries/books/latest" }
                if (!latestBooksUrl.isNullOrBlank()) {
                    add(
                        OpdsEntry(
                            id = "komga_menu_latest_books",
                            title = "最新书籍",
                            summary = "查看最近入库的单行本与章节",
                            itemCount = latestBooksCand?.itemCount,
                            subsectionUrl = latestBooksUrl,
                            navRole = "latest_books"
                        )
                    )
                }

                val allLibrariesUrl = allLibrariesCand?.subsectionUrl
                    ?: browseFeed?.feedUrl?.takeIf { it.isNotBlank() }
                    ?: v2Base?.let { "$it/libraries" }
                if (!allLibrariesUrl.isNullOrBlank()) {
                    add(
                        OpdsEntry(
                            id = "komga_menu_all_libraries",
                            title = "全部书库",
                            summary = "按书库分类浏览全部目录",
                            itemCount = allLibrariesCand?.itemCount,
                            subsectionUrl = allLibrariesUrl,
                            navRole = "all_libraries"
                        )
                    )
                }

                // Preserve any extra non-wrapper, non-inline-shelf top-level entries (e.g. Collections / Read Lists)
                val excludedKeys = KOMGA_WRAPPER_KEYS +
                    KOMGA_KEEP_READING_KEYS +
                    KOMGA_ON_DECK_KEYS +
                    KOMGA_ALL_SERIES_KEYS +
                    KOMGA_LATEST_SERIES_KEYS +
                    KOMGA_LATEST_BOOKS_KEYS +
                    KOMGA_ALL_LIBRARIES_KEYS
                val seenUrls = mapNotNullTo(HashSet()) { entry ->
                    entry.subsectionUrl?.let(::normalizeStaticUrl)
                }
                rootFeed.navigationItems.forEach { nav ->
                    val lower = nav.title.trim().lowercase(Locale.US)
                    if (lower in excludedKeys) return@forEach
                    val normUrl = nav.subsectionUrl?.let(::normalizeStaticUrl)
                    if (normUrl != null && !seenUrls.add(normUrl)) return@forEach
                    val role = when (lower) {
                        "collections" -> "collections"
                        "read lists", "readlists" -> "readlists"
                        else -> ""
                    }
                    add(
                        nav.copy(
                            title = translateKomgaTitle(nav.title),
                            navRole = role,
                            children = nav.children.map { translateEntryRecursive(it) }
                        )
                    )
                }
            }

            fun resolvePreviewGroup(
                targetTitle: String,
                groupId: String,
                titleKeys: Set<String>,
                urlSuffix: String,
                fallbackFeed: OpdsFeed?,
                fallbackMoreUrl: String?
            ): OpdsSectionGroup? {
                val matchedGroup = allGroups.firstOrNull { g ->
                    val lower = g.title.trim().lowercase(Locale.US)
                    lower in titleKeys ||
                        (g.moreUrl ?: "").substringBefore('?').trimEnd('/').lowercase(Locale.US).endsWith(urlSuffix)
                }
                if (matchedGroup != null) {
                    val pubs = matchedGroup.publications.map { pub ->
                        val groupsList = (listOf(targetTitle) + pub.groupTitles.map(::translateKomgaTitle))
                            .filter { it.isNotBlank() }
                            .distinct()
                        pub.copy(groupTitle = targetTitle, groupTitles = groupsList)
                    }
                    return matchedGroup.copy(
                        id = groupId,
                        title = targetTitle,
                        moreUrl = matchedGroup.moreUrl ?: fallbackMoreUrl,
                        publications = pubs
                    )
                }
                if (fallbackFeed != null) {
                    val books = fallbackFeed.allBooks.map { pub ->
                        val groupsList = (listOf(targetTitle) + pub.groupTitles.map(::translateKomgaTitle))
                            .filter { it.isNotBlank() }
                            .distinct()
                        pub.copy(groupTitle = targetTitle, groupTitles = groupsList)
                    }
                    return OpdsSectionGroup(
                        id = groupId,
                        title = targetTitle,
                        itemCount = books.size.takeIf { it > 0 },
                        moreUrl = fallbackFeed.feedUrl.ifBlank { fallbackMoreUrl },
                        nextPageUrl = fallbackFeed.nextPageUrl,
                        publications = books
                    )
                }
                if (!fallbackMoreUrl.isNullOrBlank()) {
                    return OpdsSectionGroup(
                        id = groupId,
                        title = targetTitle,
                        itemCount = 0,
                        moreUrl = fallbackMoreUrl,
                        publications = emptyList()
                    )
                }
                return null
            }

            val keepReadingGroup = resolvePreviewGroup(
                targetTitle = "继续阅读",
                groupId = "komga_keep_reading",
                titleKeys = KOMGA_KEEP_READING_KEYS,
                urlSuffix = "/keep-reading",
                fallbackFeed = keepReadingFeed,
                fallbackMoreUrl = v2Base?.let { "$it/libraries/keep-reading" }
            )
            val onDeckGroup = resolvePreviewGroup(
                targetTitle = "待读队列",
                groupId = "komga_on_deck",
                titleKeys = KOMGA_ON_DECK_KEYS,
                urlSuffix = "/on-deck",
                fallbackFeed = onDeckFeed,
                fallbackMoreUrl = v2Base?.let { "$it/libraries/on-deck" }
            )

            // Only Keep Reading + On Deck are rendered as inline preview shelves on the root page.
            val rootPreviewGroups = listOfNotNull(keepReadingGroup, onDeckGroup)

            return rootFeed.copy(
                title = translateKomgaTitle(rootFeed.title),
                entries = emptyList(),
                navigationItems = menuEntries,
                subsections = menuEntries,
                groups = rootPreviewGroups,
                startUrl = null,
                upUrl = null,
                prevPageUrl = null,
                nextPageUrl = null,
                isKomgaRootCatalog = true
            )
        }

        fun adaptOpds2SubFeed(feed: OpdsFeed): OpdsFeed {
            if (!feed.isOpds2) return feed

            val pathLower = feed.feedUrl.substringBefore('?').trimEnd('/').lowercase(Locale.US)
            val isExplicitShelfPage = pathLower.endsWith("/keep-reading") || pathLower.endsWith("/on-deck")
            val shelfExclusionKeys = KOMGA_KEEP_READING_KEYS + KOMGA_ON_DECK_KEYS

            fun isKeepReadingOrOnDeckLinkOrTitle(title: String, url: String?): Boolean {
                if (title.trim().lowercase(Locale.US) in shelfExclusionKeys) return true
                val u = url.orEmpty().substringBefore('?').trimEnd('/').lowercase(Locale.US)
                return u.endsWith("/keep-reading") || u.endsWith("/on-deck")
            }

            val cleanedNavs = mutableListOf<OpdsEntry>()
            val seenNavKeys = HashSet<String>()
            fun addCleanNav(raw: OpdsEntry) {
                val lower = raw.title.trim().lowercase(Locale.US)
                if (lower in KOMGA_WRAPPER_KEYS) {
                    raw.children.forEach { addCleanNav(it) }
                    return
                }
                if (!isExplicitShelfPage && isKeepReadingOrOnDeckLinkOrTitle(raw.title, raw.subsectionUrl)) {
                    return
                }
                val translated = translateEntryRecursive(raw)
                val key = (translated.subsectionUrl ?: translated.acquisitionUrl ?: translated.title)
                    .trim()
                    .lowercase(Locale.US)
                if (seenNavKeys.add(key)) {
                    cleanedNavs.add(translated)
                }
            }
            feed.navigationItems.forEach { addCleanNav(it) }

            val filteredGroups = if (isExplicitShelfPage) {
                feed.groups
            } else {
                feed.groups.filterNot { grp ->
                    isKeepReadingOrOnDeckLinkOrTitle(grp.title, grp.moreUrl ?: grp.nextPageUrl)
                }
            }

            val translatedGroups = filteredGroups.map { grp ->
                val tTitle = translateKomgaTitle(grp.title)
                grp.copy(
                    title = tTitle,
                    navigationItems = grp.navigationItems.map(::translateEntryRecursive),
                    publications = grp.publications.map { pub ->
                        pub.copy(
                            groupTitle = tTitle,
                            groupTitles = (listOf(tTitle) + pub.groupTitles.map(::translateKomgaTitle))
                                .filter { it.isNotBlank() }
                                .distinct()
                        )
                    }
                )
            }

            val isPureNav = feed.publications.isEmpty() && translatedGroups.isEmpty() && cleanedNavs.isNotEmpty()
            val pureNavSubsections = if (isPureNav) cleanedNavs.filter { !it.isAcquisitionBook } else emptyList()

            return feed.copy(
                title = translateKomgaTitle(feed.title),
                navigationItems = cleanedNavs,
                subsections = pureNavSubsections,
                entries = pureNavSubsections,
                groups = translatedGroups,
                isKomgaRootCatalog = false
            )
        }

        private fun translateEntryRecursive(entry: OpdsEntry): OpdsEntry {
            val lower = entry.title.trim().lowercase(Locale.US)
            val role = when {
                entry.navRole.isNotBlank() -> entry.navRole
                lower in KOMGA_ALL_SERIES_KEYS -> "all_series"
                lower in KOMGA_LATEST_SERIES_KEYS -> "latest_series"
                lower in KOMGA_LATEST_BOOKS_KEYS -> "latest_books"
                lower in KOMGA_ALL_LIBRARIES_KEYS -> "all_libraries"
                lower == "collections" -> "collections"
                lower == "read lists" || lower == "readlists" -> "readlists"
                else -> ""
            }
            return entry.copy(
                title = translateKomgaTitle(entry.title),
                groupTitle = translateKomgaTitle(entry.groupTitle),
                groupTitles = entry.groupTitles.map(::translateKomgaTitle),
                navRole = role,
                children = entry.children.map(::translateEntryRecursive)
            )
        }
    }

    private fun parseFeedPayload(baseUrl: String, contentType: String, body: String): OpdsFeed {
        val trimmed = body.trimStart()
        val looksLikeJson = trimmed.startsWith("{") ||
            (contentType.contains("json", ignoreCase = true) && !trimmed.startsWith("<"))
        return if (looksLikeJson) {
            parseOpds2Json(baseUrl, body, contentType)
        } else {
            parseOpds1AtomXml(baseUrl, body)
        }
    }

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.asPrim(): JsonPrimitive? = this as? JsonPrimitive
    private fun JsonObject.str(key: String): String = this[key]?.asPrim()?.contentOrNull.orEmpty()
    private fun JsonObject.bool(key: String): Boolean = this[key]?.asPrim()?.booleanOrNull ?: false
}
