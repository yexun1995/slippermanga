package com.example

import com.example.data.model.LanraragiSortOrder
import com.example.data.remote.LanraragiClient
import com.example.data.remote.OpdsClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanraragiAndOpdsTest {

    @Test
    fun `lanraragi archives json parsing extracts artist date_added and size`() {
        val raw = """
            {
              "data": [
                {
                  "arcid": "arc_001",
                  "title": "Blue Archive Sketchbook",
                  "tags": "artist:Hoshino, date_added:1735689600, language:japanese",
                  "pagecount": 48,
                  "progress": 12,
                  "size": 52428800,
                  "lastreadtime": 1735776000
                },
                {
                  "arcid": "arc_002",
                  "title": "Alpha Anthology",
                  "tags": "author:Mizuki, date_added:1735600000",
                  "pagecount": 24,
                  "progress": 0,
                  "size": 10485760
                }
              ],
              "recordsFiltered": 2,
              "recordsTotal": 2
            }
        """.trimIndent()

        val list = LanraragiClient.parseArchivesJson(raw)
        assertEquals(2, list.size)
        val first = list[0]
        assertEquals("arc_001", first.arcId)
        assertEquals("Hoshino", first.artist)
        assertEquals(1_735_689_600_000L, first.dateAddedEpochMs)
        assertEquals(1_735_776_000_000L, first.lastReadEpochMs)
        assertEquals(52_428_800L, first.sizeBytes)

        val second = list[1]
        assertEquals("Mizuki", second.artist)
        assertEquals(1_735_600_000_000L, second.dateAddedEpochMs)
    }

    @Test
    fun `lanraragi author stats parsing merges artist and author namespaces cleanly`() {
        val statsJson = """
            [
              {"namespace":"tag","text":"full color","weight":20},
              {"namespace":"artist","text":"Nekomata","weight":12},
              {"namespace":"author","text":"nekomata","weight":4},
              {"namespace":"author","text":"Shirakami","weight":8},
              {"namespace":"artist","text":"Aoi","weight":3}
            ]
        """.trimIndent()

        val authors = LanraragiClient.parseAuthorStatsJson(statsJson)
        assertEquals(3, authors.size)
        assertEquals("Nekomata", authors[0].name)
        assertEquals(12, authors[0].weight)
        assertEquals("Aoi", authors[1].name)
        assertEquals("Shirakami", authors[2].name)

        assertEquals("date_added", LanraragiSortOrder.UPDATED_DESC.apiSortBy)
        assertEquals("desc", LanraragiSortOrder.UPDATED_DESC.apiOrder)
        assertNull(LanraragiSortOrder.SIZE_DESC.apiSortBy)
    }

    @Test
    fun `opds v2 root with groups navigation facets and publications parses completely`() {
        val opds2Json = """
            {
              "metadata": {
                "title": "Komga OPDS v2"
              },
              "links": [
                { "rel": "self", "href": "/opds/v2/catalog", "type": "application/opds+json" },
                { "rel": ["search"], "href": "/opds/v2/search{?query}", "type": "application/opds+json", "templated": true },
                { "rel": "next", "href": "catalog?page=2", "type": "application/opds+json" }
              ],
              "navigation": [
                { "title": "Recommended", "href": "/opds/v2/recommended", "type": "application/opds+json", "rel": "subsection" },
                {
                  "title": "Browse",
                  "href": "/opds/v2/browse",
                  "type": "application/opds+json",
                  "children": [
                    { "title": "All Series", "href": "/opds/v2/series", "type": "application/opds+json" }
                  ]
                }
              ],
              "facets": [
                {
                  "metadata": { "title": "Reading Status" },
                  "links": [
                    { "title": "Unread", "href": "/opds/v2/catalog?status=UNREAD", "properties": { "numberOfItems": 14 } }
                  ]
                }
              ],
              "groups": [
                {
                  "metadata": { "title": "Recently Added Books" },
                  "links": [
                    { "rel": "self", "href": "/opds/v2/books/latest", "type": "application/opds+json" }
                  ],
                  "publications": [
                    {
                      "metadata": {
                        "identifier": "book-101",
                        "title": { "en": "Volume 01", "zh-CN": "第一卷" },
                        "author": [{ "name": "Sensei A" }]
                      },
                      "links": [
                        { "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/101/file", "type": "application/vnd.comicbook+zip" }
                      ],
                      "images": [
                        { "rel": ["http://opds-spec.org/image/thumbnail"], "href": "/api/v1/books/101/thumbnail", "type": "image/jpeg" }
                      ]
                    },
                    {
                      "metadata": {
                        "identifier": "book-102",
                        "title": "Volume 02",
                        "author": "Sensei B"
                      },
                      "links": [
                        { "rel": "self", "href": "/opds/v2/publications/102", "type": "application/opds-publication+json" },
                        { "rel": "http://opds-spec.org/acquisition/open-access", "href": "/api/v1/books/102/manifest", "type": "application/opds-publication+json" }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val feed = OpdsClient.parseFeedForTest(
            baseUrl = "https://comics.example.com/opds/v2/catalog",
            contentType = "application/opds+json",
            body = opds2Json
        )

        assertEquals("Komga OPDS v2", feed.title)
        assertEquals("https://comics.example.com/opds/v2/catalog?page=2", feed.nextPageUrl)
        assertEquals(
            "https://comics.example.com/opds/v2/search?query=One%20Piece",
            OpdsClient.buildSearchUrl(feed.searchUrlTemplate!!, "One Piece")
        )
        assertEquals(1, feed.facets.size)
        assertEquals("Reading Status", feed.facets[0].title)
        assertEquals("https://comics.example.com/opds/v2/catalog?status=UNREAD", feed.facets[0].links[0].href)
        assertEquals(14, feed.facets[0].links[0].count)

        // Strictly partitioned: navigationItems / groups / publications must NOT be merged into entries
        assertEquals(2, feed.navigationItems.size)
        val recommended = feed.navigationItems[0]
        assertEquals("Recommended", recommended.title)
        assertEquals("https://comics.example.com/opds/v2/recommended", recommended.subsectionUrl)
        assertFalse(recommended.isAcquisitionBook)

        val browse = feed.navigationItems[1]
        assertEquals("Browse", browse.title)
        assertEquals("https://comics.example.com/opds/v2/browse", browse.subsectionUrl)
        assertEquals(1, browse.children.size)
        assertEquals("All Series", browse.children[0].title)
        assertEquals("https://comics.example.com/opds/v2/series", browse.children[0].subsectionUrl)

        assertEquals(1, feed.groups.size)
        val latestGroup = feed.groups[0]
        assertEquals("Recently Added Books", latestGroup.title)
        assertEquals("https://comics.example.com/opds/v2/books/latest", latestGroup.moreUrl)
        assertEquals(2, latestGroup.publications.size)

        val book1 = latestGroup.publications[0]
        assertEquals("book-101", book1.id)
        assertEquals("第一卷", book1.title)
        assertEquals("Sensei A", book1.author)
        assertEquals("Recently Added Books", book1.groupTitle)
        assertTrue(book1.isAcquisitionBook)
        assertEquals("https://comics.example.com/api/v1/books/101/file", book1.acquisitionUrl)
        assertEquals("https://comics.example.com/api/v1/books/101/thumbnail", book1.thumbnailUrl)

        val book2 = latestGroup.publications[1]
        assertEquals("book-102", book2.id)
        assertTrue(book2.isAcquisitionBook)
        assertEquals("https://comics.example.com/api/v1/books/102/manifest", book2.publicationManifestUrl)

        // Combined entries list is strictly empty when feed contains groups/publications
        assertTrue(feed.publications.isEmpty())
        assertTrue(feed.entries.isEmpty())
        assertEquals(2, feed.allBooks.size)
    }

    @Test
    fun `opds v2 root catalog exposes only navigation and empty books without self-reference`() {
        val komgaRootJson = """
            {
              "metadata": { "title": "Komga" },
              "links": [
                { "rel": "self", "href": "/opds/v2/catalog", "type": "application/opds+json" },
                { "rel": "start", "href": "/opds/v2/catalog", "type": "application/opds+json" },
                { "rel": ["search"], "href": "/opds/v2/search{?query}", "type": "application/opds+json", "templated": true }
              ],
              "navigation": [
                { "title": "Recommended", "href": "/opds/v2/recommended", "type": "application/opds+json" },
                {
                  "title": "Browse",
                  "href": "/opds/v2/libraries",
                  "type": "application/opds+json",
                  "properties": { "numberOfItems": 3 },
                  "children": [
                    { "title": "Manga Library", "href": "/opds/v2/libraries/lib1", "type": "application/opds+json" },
                    { "title": "Comics Library", "href": "/opds/v2/libraries/lib2", "type": "application/opds+json" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val feed = OpdsClient.parseFeedForTest(
            baseUrl = "https://komga.example.com/opds/v2/catalog",
            contentType = "application/opds+json",
            body = komgaRootJson
        )

        assertTrue(feed.isOpds2)
        assertTrue(feed.isPureNavigationFeed)
        assertEquals(2, feed.navigationItems.size)
        assertEquals("Recommended", feed.navigationItems[0].title)
        assertEquals("Browse", feed.navigationItems[1].title)
        assertEquals(3, feed.navigationItems[1].itemCount)
        assertEquals(2, feed.navigationItems[1].children.size)
        assertTrue(feed.groups.isEmpty())
        assertTrue(feed.publications.isEmpty())
        assertTrue(feed.allBooks.isEmpty())
        assertNull(feed.startUrl) // Self-reference rejected
        // On pure-navigation feed, entries exposes ONLY navigation items and zero publications
        assertEquals(2, feed.entries.size)
        assertTrue(feed.entries.none { it.isAcquisitionBook })
    }

    @Test
    fun `opds v2 library feed keeps groups cleanly partitioned with group next and multi-group dedup`() {
        val libraryJson = """
            {
              "metadata": { "title": "Manga Library" },
              "links": [
                { "rel": "self", "href": "/opds/v2/libraries/lib1", "type": "application/opds+json" },
                { "rel": "up", "href": "/opds/v2/catalog", "type": "application/opds+json" }
              ],
              "navigation": [
                { "title": "All Series", "href": "/opds/v2/libraries/lib1/series", "type": "application/opds+json", "properties": { "numberOfItems": 42 } }
              ],
              "groups": [
                {
                  "metadata": { "title": "Keep Reading", "numberOfItems": 5 },
                  "links": [
                    { "rel": "next", "href": "/opds/v2/libraries/lib1/keep-reading?page=2", "type": "application/opds+json" }
                  ],
                  "publications": [
                    {
                      "metadata": { "identifier": "b1", "title": "Shared Book", "author": "Author X", "numberOfPages": 190 },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/b1/file", "type": "application/vnd.comicbook+zip" }]
                    },
                    {
                      "metadata": { "identifier": "b2", "title": "Group 1 Exclusive", "author": "Author Y" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/b2/file", "type": "application/vnd.comicbook+zip" }]
                    }
                  ]
                },
                {
                  "metadata": { "title": "Recently Added", "numberOfItems": 8 },
                  "links": [
                    { "rel": "self", "href": "/opds/v2/libraries/lib1/recent", "type": "application/opds+json" }
                  ],
                  "navigation": [
                    { "title": "Filter By Tag", "href": "/opds/v2/libraries/lib1/tags", "type": "application/opds+json" }
                  ],
                  "publications": [
                    {
                      "metadata": { "identifier": "b1-dup", "title": "Shared Book", "author": "Author X" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/b1/file", "type": "application/vnd.comicbook+zip" }]
                    },
                    {
                      "metadata": { "identifier": "b3", "title": "Group 2 Exclusive", "author": "Author Z" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/b3/file", "type": "application/vnd.comicbook+zip" }]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val feed = OpdsClient.parseFeedForTest(
            baseUrl = "https://komga.example.com/opds/v2/libraries/lib1",
            contentType = "application/opds+json",
            body = libraryJson
        )

        assertEquals("https://komga.example.com/opds/v2/catalog", feed.upUrl)
        assertEquals(1, feed.navigationItems.size)
        assertEquals("All Series", feed.navigationItems[0].title)
        assertEquals(42, feed.navigationItems[0].itemCount)

        assertEquals(2, feed.groups.size)
        val group0 = feed.groups[0]
        val group1 = feed.groups[1]

        assertEquals("Keep Reading", group0.title)
        assertEquals(5, group0.itemCount)
        assertEquals("https://komga.example.com/opds/v2/libraries/lib1/keep-reading?page=2", group0.nextPageUrl)
        assertEquals(2, group0.publications.size)
        assertTrue(group0.navigationItems.isEmpty())
        assertTrue(group0.publications.none { !it.isAcquisitionBook })
        assertEquals(listOf("b1", "b2"), group0.publications.map { it.id })

        assertEquals("Recently Added", group1.title)
        assertEquals("https://komga.example.com/opds/v2/libraries/lib1/recent", group1.moreUrl)
        assertEquals(1, group1.navigationItems.size)
        assertEquals("Filter By Tag", group1.navigationItems[0].title)
        assertEquals(2, group1.publications.size)
        assertEquals(listOf("b1-dup", "b3"), group1.publications.map { it.id })

        // Deduplicated catalog book list retains memberships of both groups
        assertEquals(3, feed.allBooks.size)
        val shared = feed.allBooks.first { it.acquisitionUrl == "https://komga.example.com/api/v1/books/b1/file" }
        assertEquals(listOf("Keep Reading", "Recently Added"), shared.groupTitles)
        assertEquals(190, shared.pageCount)

        // Navigation never leaks into books and entries stays empty on structured group feed
        assertTrue(feed.publications.isEmpty())
        assertTrue(feed.entries.isEmpty())
    }

    @Test
    fun `opds v2 single publication manifest never triggers on plain links alone`() {
        val emptyCatalogWithLinks = """
            {
              "metadata": { "title": "Empty Filtered Shelf" },
              "links": [
                { "rel": "self", "href": "/opds/v2/libraries/lib1?tag=none", "type": "application/opds+json" },
                { "rel": "alternate", "href": "/libraries/1", "type": "text/html" }
              ]
            }
        """.trimIndent()

        val emptyFeed = OpdsClient.parseFeedForTest(
            baseUrl = "https://komga.example.com/opds/v2/libraries/lib1?tag=none",
            contentType = "application/opds+json",
            body = emptyCatalogWithLinks
        )
        assertTrue(emptyFeed.publications.isEmpty())
        assertTrue(emptyFeed.entries.isEmpty())
        assertTrue(emptyFeed.allBooks.isEmpty())

        val singlePublicationJson = """
            {
              "metadata": { "identifier": "single-pub-9", "title": "Single Volume" },
              "links": [
                { "rel": "self", "href": "/opds/v2/publications/9", "type": "application/opds-publication+json" },
                { "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/9/file", "type": "application/vnd.comicbook+zip" }
              ],
              "readingOrder": [
                { "href": "/api/v1/books/9/pages/1", "type": "image/jpeg" }
              ]
            }
        """.trimIndent()

        val pubFeed = OpdsClient.parseFeedForTest(
            baseUrl = "https://komga.example.com/opds/v2/publications/9",
            contentType = "application/opds-publication+json",
            body = singlePublicationJson
        )
        assertEquals(1, pubFeed.publications.size)
        assertEquals("Single Volume", pubFeed.publications[0].title)
        assertEquals("https://komga.example.com/api/v1/books/9/file", pubFeed.publications[0].acquisitionUrl)
    }

    @Test
    fun `opds v12 atom xml catalog regression check remains intact`() {
        val atomXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Calibre OPDS 1.2</title>
              <link rel="next" href="/opds/all?offset=20" type="application/atom+xml;profile=opds-catalog;kind=acquisition"/>
              <entry>
                <id>urn:uuid:folder-1</id>
                <title>By Author</title>
                <link rel="subsection" href="/opds/authors" type="application/atom+xml;profile=opds-catalog;kind=navigation"/>
              </entry>
              <entry>
                <id>urn:uuid:book-1</id>
                <title>Sample Comic CBZ</title>
                <author><name>Manga Author</name></author>
                <summary>First chapter</summary>
                <link rel="http://opds-spec.org/acquisition" href="/download/sample.cbz" type="application/vnd.comicbook+zip"/>
                <link rel="http://opds-spec.org/image/thumbnail" href="/cover/sample.jpg" type="image/jpeg"/>
              </entry>
            </feed>
        """.trimIndent()

        val feed = OpdsClient.parseFeedForTest(
            baseUrl = "http://192.168.1.5:8080/opds",
            contentType = "application/atom+xml",
            body = atomXml
        )

        assertEquals("Calibre OPDS 1.2", feed.title)
        assertEquals("http://192.168.1.5:8080/opds/all?offset=20", feed.nextPageUrl)
        assertEquals(2, feed.entries.size)

        val folder = feed.entries[0]
        assertFalse(folder.isAcquisitionBook)
        assertEquals("http://192.168.1.5:8080/opds/authors", folder.subsectionUrl)

        val book = feed.entries[1]
        assertTrue(book.isAcquisitionBook)
        assertEquals("Manga Author", book.author)
        assertEquals("http://192.168.1.5:8080/download/sample.cbz", book.acquisitionUrl)
        assertEquals("http://192.168.1.5:8080/cover/sample.jpg", book.thumbnailUrl)
    }

    @Test
    fun `komga opds v2 root adaptation removes recommended and browse and surfaces chinese menu plus inline previews`() {
        val komgaRootJson = """
            {
              "metadata": { "title": "Komga" },
              "links": [
                { "rel": "self", "href": "/opds/v2/catalog", "type": "application/opds+json" },
                { "rel": ["search"], "href": "/opds/v2/search{?query}", "type": "application/opds+json", "templated": true }
              ],
              "navigation": [
                { "title": "Recommended", "href": "/opds/v2/recommended", "type": "application/opds+json" },
                {
                  "title": "Browse",
                  "href": "/opds/v2/libraries",
                  "type": "application/opds+json",
                  "properties": { "numberOfItems": 2 },
                  "children": [
                    { "title": "All Series", "href": "/opds/v2/series", "type": "application/opds+json", "properties": { "numberOfItems": 120 } }
                  ]
                }
              ],
              "groups": [
                {
                  "metadata": { "title": "Keep Reading", "numberOfItems": 2 },
                  "links": [{ "rel": "self", "href": "/opds/v2/books/keep-reading", "type": "application/opds+json" }],
                  "publications": [
                    {
                      "metadata": { "identifier": "kr-1", "title": "Reading Vol 1" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/kr-1/file", "type": "application/vnd.comicbook+zip" }],
                      "images": [{ "href": "/api/v1/books/kr-1/thumbnail", "width": 300 }]
                    }
                  ]
                },
                {
                  "metadata": { "title": "On Deck", "numberOfItems": 1 },
                  "links": [{ "rel": "self", "href": "/opds/v2/books/on-deck", "type": "application/opds+json" }],
                  "publications": [
                    {
                      "metadata": { "identifier": "od-1", "title": "Next Up Vol 2" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/od-1/file", "type": "application/vnd.comicbook+zip" }]
                    }
                  ]
                },
                {
                  "metadata": { "title": "Latest Books", "numberOfItems": 30 },
                  "links": [{ "rel": "self", "href": "/opds/v2/books/latest", "type": "application/opds+json" }],
                  "publications": [
                    {
                      "metadata": { "identifier": "lb-1", "title": "Brand New Book" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/lb-1/file", "type": "application/vnd.comicbook+zip" }]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val rawRoot = OpdsClient.parseFeedForTest(
            baseUrl = "https://komga.example.com/opds/v2/catalog",
            contentType = "application/opds+json",
            body = komgaRootJson
        )
        val adapted = OpdsClient.adaptKomgaOpds2RootFeed(rawRoot)

        assertTrue(adapted.isKomgaRootCatalog)
        assertTrue(adapted.navigationItems.none { it.title.equals("Recommended", true) || it.title.equals("Browse", true) })
        assertEquals(
            listOf("全部系列", "最新系列", "最新书籍", "全部书库"),
            adapted.navigationItems.map { it.title }
        )
        assertEquals("https://komga.example.com/opds/v2/series", adapted.navigationItems[0].subsectionUrl)
        assertEquals(120, adapted.navigationItems[0].itemCount)
        assertEquals("https://komga.example.com/opds/v2/libraries/series/latest", adapted.navigationItems[1].subsectionUrl)
        assertEquals("https://komga.example.com/opds/v2/books/latest", adapted.navigationItems[2].subsectionUrl)
        assertEquals("https://komga.example.com/opds/v2/libraries", adapted.navigationItems[3].subsectionUrl)

        // Root inline previews show ONLY 继续阅读 + 待读队列 (Latest Books moved to menu option)
        assertEquals(listOf("继续阅读", "待读队列"), adapted.groups.map { it.title })
        assertEquals("Reading Vol 1", adapted.groups[0].publications[0].title)
        assertEquals("Next Up Vol 2", adapted.groups[1].publications[0].title)
        assertNull(adapted.nextPageUrl)
    }

    @Test
    fun `komga opds v2 root adaptation discovers libraries series from browseFeed and strips keep reading on subpages`() {
        val navOnlyRootJson = """
            {
              "metadata": { "title": "Komga" },
              "navigation": [
                { "title": "Recommended", "href": "/opds/v2/recommended", "type": "application/opds+json" },
                { "title": "Browse", "href": "/opds/v2/libraries", "type": "application/opds+json" }
              ]
            }
        """.trimIndent()
        val browseLibrariesJson = """
            {
              "metadata": { "title": "All Libraries" },
              "navigation": [
                { "title": "All Series", "href": "/opds/v2/libraries/series", "type": "application/opds+json", "properties": { "numberOfItems": 88 } },
                { "title": "Manga Library", "href": "/opds/v2/libraries/lib-1", "type": "application/opds+json" }
              ],
              "groups": [
                {
                  "metadata": { "title": "Keep Reading" },
                  "links": [{ "rel": "self", "href": "/opds/v2/libraries/keep-reading", "type": "application/opds+json" }],
                  "publications": [
                    {
                      "metadata": { "identifier": "kr-lib", "title": "Ongoing Book" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/kr-lib/file", "type": "application/vnd.comicbook+zip" }]
                    }
                  ]
                },
                {
                  "metadata": { "title": "On Deck" },
                  "links": [{ "rel": "self", "href": "/opds/v2/libraries/on-deck", "type": "application/opds+json" }],
                  "publications": [
                    {
                      "metadata": { "identifier": "od-lib", "title": "Next Book" },
                      "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/od-lib/file", "type": "application/vnd.comicbook+zip" }]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val root = OpdsClient.parseFeedForTest("https://komga.example.com/opds/v2/catalog", "application/opds+json", navOnlyRootJson)
        val browse = OpdsClient.parseFeedForTest("https://komga.example.com/opds/v2/libraries", "application/opds+json", browseLibrariesJson)

        val adaptedRoot = OpdsClient.adaptKomgaOpds2RootFeed(
            rootFeed = root,
            browseFeed = browse
        )
        assertEquals("https://komga.example.com/opds/v2/libraries/series", adaptedRoot.navigationItems[0].subsectionUrl)
        assertEquals(88, adaptedRoot.navigationItems[0].itemCount)
        assertEquals(listOf("继续阅读", "待读队列"), adaptedRoot.groups.map { it.title })
        assertEquals("Ongoing Book", adaptedRoot.groups[0].publications.single().title)
        assertEquals("Next Book", adaptedRoot.groups[1].publications.single().title)

        // Sub-page adaptation for 「全部书库」 must strip bottom Keep Reading and On Deck groups
        val adaptedSub = OpdsClient.adaptOpds2SubFeed(browse)
        assertEquals("全部书库", adaptedSub.title)
        assertTrue(adaptedSub.groups.isEmpty())
        assertEquals(listOf("全部系列", "Manga Library"), adaptedSub.navigationItems.map { it.title })
    }

    @Test
    fun `komga opds v2 root adaptation hydrates keep reading and on deck from supplemental feeds`() {
        val navOnlyRootJson = """
            {
              "metadata": { "title": "Komga" },
              "navigation": [
                { "title": "Recommended", "href": "/opds/v2/recommended", "type": "application/opds+json" },
                { "title": "Browse", "href": "/opds/v2/libraries", "type": "application/opds+json" }
              ]
            }
        """.trimIndent()
        val keepReadingJson = """
            {
              "metadata": { "title": "Keep Reading" },
              "publications": [
                {
                  "metadata": { "identifier": "kr-9", "title": "Resume Manga" },
                  "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/kr-9/file", "type": "application/vnd.comicbook+zip" }]
                }
              ]
            }
        """.trimIndent()
        val onDeckJson = """
            {
              "metadata": { "title": "On Deck" },
              "publications": [
                {
                  "metadata": { "identifier": "od-9", "title": "Queued Chapter" },
                  "links": [{ "rel": "http://opds-spec.org/acquisition", "href": "/api/v1/books/od-9/file", "type": "application/vnd.comicbook+zip" }]
                }
              ]
            }
        """.trimIndent()

        val root = OpdsClient.parseFeedForTest("https://komga.example.com/opds/v2/catalog", "application/opds+json", navOnlyRootJson)
        val kr = OpdsClient.parseFeedForTest("https://komga.example.com/opds/v2/books/keep-reading", "application/opds+json", keepReadingJson)
        val od = OpdsClient.parseFeedForTest("https://komga.example.com/opds/v2/books/on-deck", "application/opds+json", onDeckJson)

        val adapted = OpdsClient.adaptKomgaOpds2RootFeed(
            rootFeed = root,
            keepReadingFeed = kr,
            onDeckFeed = od
        )
        assertEquals(listOf("全部系列", "最新系列", "最新书籍", "全部书库"), adapted.navigationItems.map { it.title })
        assertEquals(listOf("继续阅读", "待读队列"), adapted.groups.map { it.title })
        assertEquals("Resume Manga", adapted.groups[0].publications.single().title)
        assertEquals("Queued Chapter", adapted.groups[1].publications.single().title)
    }

    @Test
    fun `komga opds v2 subfeed parses series covers translates sections and keeps opds v12 intact`() {
        val seriesFeedJson = """
            {
              "metadata": { "title": "All Series" },
              "links": [
                { "rel": "self", "href": "/opds/v2/series?page=1", "type": "application/opds+json" },
                { "rel": "previous", "href": "/opds/v2/series?page=0", "type": "application/opds+json" },
                { "rel": "next", "href": "/opds/v2/series?page=2", "type": "application/opds+json" }
              ],
              "navigation": [
                {
                  "title": "Dorohedoro",
                  "href": "/opds/v2/series/s-1",
                  "type": "application/opds+json",
                  "properties": { "numberOfItems": 23 },
                  "images": [
                    { "href": "/api/v1/series/s-1/thumbnail", "width": 300, "type": "image/jpeg" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsedSub = OpdsClient.parseFeedForTest(
            baseUrl = "https://komga.example.com/opds/v2/series?page=1",
            contentType = "application/opds+json",
            body = seriesFeedJson
        )
        val adaptedSub = OpdsClient.adaptOpds2SubFeed(parsedSub)

        assertFalse(adaptedSub.isKomgaRootCatalog)
        assertEquals("全部系列", adaptedSub.title)
        assertEquals("https://komga.example.com/opds/v2/series?page=0", adaptedSub.prevPageUrl)
        assertEquals("https://komga.example.com/opds/v2/series?page=2", adaptedSub.nextPageUrl)
        val seriesItem = adaptedSub.navigationItems.single()
        assertEquals("Dorohedoro", seriesItem.title)
        assertFalse(seriesItem.isAcquisitionBook)
        assertEquals("https://komga.example.com/api/v1/series/s-1/thumbnail", seriesItem.thumbnailUrl)

        val v1Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Calibre OPDS</title>
              <entry>
                <id>urn:uuid:nav-1</id>
                <title>Recommended</title>
                <link rel="subsection" href="/opds/rec" type="application/atom+xml"/>
              </entry>
            </feed>
        """.trimIndent()
        val v1Feed = OpdsClient.parseFeedForTest("http://192.168.1.5:8080/opds", "application/atom+xml", v1Xml)
        val v1AfterSub = OpdsClient.adaptOpds2SubFeed(v1Feed)
        assertFalse(v1AfterSub.isOpds2)
        assertEquals("Recommended", v1AfterSub.entries.single().title)
    }
}
