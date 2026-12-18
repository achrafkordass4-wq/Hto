package com.example.network

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EKentaiScraperTest {

    @Test
    fun buildFeedUrl_defaultsToQ1369() {
        val url = EKentaiScraper.buildFeedUrl()
        assertEquals("https://e-hentai.org/?q=1369", url)
    }

    @Test
    fun buildFeedUrl_appliesCategoryBitmaskAndFilters() {
        val selected = setOf(EKentaiCategory.MANGA, EKentaiCategory.DOUJINSHI)
        val filter = EKentaiFilterState(
            selectedCategories = selected,
            minRating = 4,
            minPages = 20,
            maxPages = 120,
            includeExpunged = true,
            onlyTorrents = true,
            disableLangFilter = true,
            disableUploaderFilter = true,
            disableTagFilter = true
        )
        val expectedMask = EKentaiCategory.entries
            .filterNot { selected.contains(it) }
            .sumOf { it.bitMask }
        assertEquals(1020, expectedMask)

        val url = EKentaiScraper.buildFeedUrl(
            mode = EKentaiFeedMode.LATEST,
            query = "vanilla",
            filter = filter,
            nextCursor = "3100500"
        )
        assertTrue(url.contains("f_search=vanilla"))
        assertTrue(url.contains("f_cats=1020"))
        assertTrue(url.contains("f_sr=on"))
        assertTrue(url.contains("f_srdd=4"))
        assertTrue(url.contains("f_sp=on"))
        assertTrue(url.contains("f_spf=20"))
        assertTrue(url.contains("f_spt=120"))
        assertTrue(url.contains("f_sh=on"))
        assertTrue(url.contains("f_sto=on"))
        assertTrue(url.contains("f_sfl=on"))
        assertTrue(url.contains("f_sfu=on"))
        assertTrue(url.contains("f_sft=on"))
        assertTrue(url.contains("next=3100500"))
    }

    @Test
    fun buildFeedUrl_handlesPopularToplistAndWatched() {
        val popular = EKentaiScraper.buildFeedUrl(mode = EKentaiFeedMode.POPULAR)
        assertEquals("https://e-hentai.org/popular", popular)

        val toplist = EKentaiScraper.buildFeedUrl(
            mode = EKentaiFeedMode.TOPLIST,
            toplistRange = EKentaiToplistRange.ALL_TIME,
            pageIndex = 2
        )
        assertEquals("https://e-hentai.org/toplist.php?tl=11&p=2", toplist)

        val watched = EKentaiScraper.buildFeedUrl(mode = EKentaiFeedMode.WATCHED, query = "artist")
        assertTrue(watched.startsWith("https://e-hentai.org/watched?"))
        assertTrue(watched.contains("f_search=artist"))
    }

    @Test
    fun parseFeedHtml_parsesThumbnailGridAndPaginationCursor() {
        val html = """
            <html><body>
              <div class="itg gld">
                <div class="gl1t">
                  <div class="gl4t"><a href="https://e-hentai.org/g/2980001/abcdef1234/"><div class="glink">Sample Doujin Gallery</div></a></div>
                  <div class="gl3t"><a href="https://e-hentai.org/g/2980001/abcdef1234/"><img src="https://ehgt.org/t/01.jpg" /></a></div>
                  <div class="gl5t">
                    <div class="cs">Manga</div>
                    <div id="posted_2980001">2026-01-12 10:00</div>
                    <div class="ir" style="background-position:-16px -1px"></div>
                    <div>42 pages</div>
                  </div>
                </div>
              </div>
              <a id="unext" href="https://e-hentai.org/?q=1369&next=2980001">Next &gt;</a>
            </body></html>
        """.trimIndent()

        val page = EKentaiScraper.parseFeedHtml(html)
        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals("2980001", item.gid)
        assertEquals("abcdef1234", item.token)
        assertEquals("Sample Doujin Gallery", item.title)
        assertEquals("Manga", item.category)
        assertEquals("https://ehgt.org/t/01.jpg", item.coverUrl)
        assertEquals(42, item.pages)
        assertEquals(4.0f, item.rating, 0.01f)
        assertTrue(page.hasNextPage)
        assertEquals("2980001", page.nextCursor)
    }

    @Test
    fun parseFeedHtml_parsesCompactTableLayout() {
        val html = """
            <html><body>
              <table class="itg gltc">
                <tr><th>Type</th><th>Published</th><th>Name</th><th>Uploader</th></tr>
                <tr>
                  <td class="gl1c"><div class="cn">Doujinshi</div></td>
                  <td class="gl2c"><div class="glthumb"><img data-src="https://ehgt.org/t/compact.jpg" /></div><div id="posted_555">2026-02-01</div><div class="ir" style="background-position:0px -21px"></div></td>
                  <td class="gl3c"><a href="/g/555/deadbeef99/"><div class="glink">Compact Title</div></a><div class="gt" title="language:english">english</div></td>
                  <td class="gl4c"><a href="/uploader/u1">uploader1</a><div>18 pages</div></td>
                </tr>
              </table>
            </body></html>
        """.trimIndent()

        val page = EKentaiScraper.parseFeedHtml(html)
        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals("555", item.gid)
        assertEquals("deadbeef99", item.token)
        assertEquals("Compact Title", item.title)
        assertEquals("Doujinshi", item.category)
        assertEquals("uploader1", item.uploader)
        assertEquals(18, item.pages)
        assertEquals(4.5f, item.rating, 0.01f)
        assertEquals(listOf("language:english"), item.tags)
        assertFalse(page.hasNextPage)
    }

    @Test
    fun parseGalleryDetailsHtml_extractsMetadataTagsSpritesAndComments() {
        val html = """
            <html><body>
              <div id="gd1"><div style="background:transparent url(https://ehgt.org/cover.jpg) 0 0 no-repeat"></div></div>
              <h1 id="gn">Full Detail Gallery</h1>
              <h1 id="gj">Japanese Gallery Title</h1>
              <div id="gdc"><div class="cs">Artist CG</div></div>
              <div id="gdn"><a href="/uploader/artistA">artistA</a></div>
              <div id="gdd"><table>
                <tr><td class="gdt1">Posted:</td><td class="gdt2">2026-03-04 12:34</td></tr>
                <tr><td class="gdt1">Language:</td><td class="gdt2">English TR</td></tr>
                <tr><td class="gdt1">File Size:</td><td class="gdt2">64.2 MB</td></tr>
                <tr><td class="gdt1">Length:</td><td class="gdt2">25 pages</td></tr>
                <tr><td class="gdt1">Favorited:</td><td class="gdt2">312 times</td></tr>
              </table></div>
              <div id="rating_label">Average: 4.72</div>
              <div id="rating_count">89</div>
              <div id="taglist"><table>
                <tr><td class="tc">language:</td><td><div><a href="/tag/english">english</a></div><div><a href="/tag/translated">translated</a></div></td></tr>
                <tr><td class="tc">artist:</td><td><div><a href="/tag/artist:demo">demo</a></div></td></tr>
              </table></div>
              <div id="gd5"><a href="#">Torrent Download (2)</a></div>
              <table class="ptt"><tr><td><a href="?p=0">1</a></td><td><a href="?p=1">2</a></td></tr></table>
              <div id="gdt">
                <div class="gdtm"><div style="width:100px;height:140px;background:url(https://ehgt.org/sprite.jpg) -200px -140px no-repeat"><a href="https://e-hentai.org/s/aaaa1111/100-1"><img src="https://ehgt.org/blank.gif" /></a></div></div>
                <div class="gdtl"><a href="https://e-hentai.org/s/bbbb2222/100-2"><img src="https://ehgt.org/thumb2.jpg" /></a></div>
              </div>
              <div id="cdiv">
                <div class="c1">
                  <div class="c2"><div class="c3"><a href="/user/c1">Commenter</a> on 05 March</div><div class="c5"><span id="comment_score_1">+15</span></div></div>
                  <div class="c6">Great artwork!</div>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val fallback = EKentaiGalleryItem("100", "token00", "Fallback", "Misc", "", "")
        val details = EKentaiScraper.parseGalleryDetailsHtml(html, fallback)
        assertEquals("Full Detail Gallery", details.title)
        assertEquals("Japanese Gallery Title", details.japaneseTitle)
        assertEquals("Artist CG", details.category)
        assertEquals("https://ehgt.org/cover.jpg", details.coverUrl)
        assertEquals("artistA", details.uploader)
        assertEquals("English", details.language)
        assertEquals("64.2 MB", details.fileSize)
        assertEquals(25, details.totalPages)
        assertEquals("312 times", details.favoritedCount)
        assertEquals(4.72f, details.rating, 0.01f)
        assertEquals(89, details.ratingCount)
        assertEquals(2, details.tagGroups.size)
        assertEquals(2, details.torrentCount)
        assertEquals(2, details.totalThumbPages)

        assertEquals(2, details.thumbnails.size)
        val spriteThumb = details.thumbnails[0]
        assertEquals(1, spriteThumb.pageNumber)
        assertTrue(spriteThumb.isSpriteSheet)
        assertEquals("https://ehgt.org/sprite.jpg", spriteThumb.thumbUrl)
        assertEquals(200, spriteThumb.spriteOffsetX)
        assertEquals(140, spriteThumb.spriteOffsetY)
        assertEquals(100, spriteThumb.spriteWidth)
        assertEquals(140, spriteThumb.spriteHeight)

        val directThumb = details.thumbnails[1]
        assertEquals(2, directThumb.pageNumber)
        assertFalse(directThumb.isSpriteSheet)
        assertEquals("https://ehgt.org/thumb2.jpg", directThumb.thumbUrl)

        assertEquals(1, details.comments.size)
        assertEquals("Commenter", details.comments[0].author)
        assertEquals("+15", details.comments[0].score)
        assertEquals("Great artwork!", details.comments[0].text)
    }

    @Test
    fun parseImageViewerHtml_extractsImageUrlNlTokenAndAdjacentLinks() {
        val html = """
            <html><body>
              <div id="i2"><div>001.jpg :: 1280 x 1800 :: 420.5 KB</div></div>
              <div id="i3"><img id="img" src="https://hath.network/image/001.jpg" /></div>
              <a id="prev" href="https://e-hentai.org/s/prev01/100-1">Prev</a>
              <a id="next" href="https://e-hentai.org/s/next03/100-3">Next</a>
              <a id="loadfail" onclick="return nl('12345-67890')">Click here if image fails</a>
              <div id="i6"><a href="https://e-hentai.org/fullimg.php?gid=100&page=2&key=xyz">Download original</a></div>
            </body></html>
        """.trimIndent()

        val resolved = EKentaiScraper.parseImageViewerHtml(html, "https://e-hentai.org/s/curr02/100-2")
        assertEquals("https://hath.network/image/001.jpg", resolved.imageUrl)
        assertEquals("12345-67890", resolved.nlToken)
        assertEquals("001.jpg :: 1280 x 1800 :: 420.5 KB", resolved.fileInfo)
        assertEquals("https://e-hentai.org/s/next03/100-3", resolved.nextPageUrl)
        assertEquals("https://e-hentai.org/s/prev01/100-1", resolved.prevPageUrl)
        assertTrue(resolved.originalUrl.orEmpty().contains("fullimg.php"))
    }

    @Test
    fun parseStarRatingFromIr_computesHalfAndFullStars() {
        val doc = Jsoup.parse(
            """<div id="s1" style="background-position:0px -1px"></div>
               <div id="s2" style="background-position:-32px -21px"></div>"""
        )
        assertEquals(5.0f, EKentaiScraper.parseStarRatingFromIr(doc.selectFirst("#s1")), 0.01f)
        assertEquals(2.5f, EKentaiScraper.parseStarRatingFromIr(doc.selectFirst("#s2")), 0.01f)
    }

    @Test
    fun parseGalleryDetailsHtml_handlesLastPagePttAndBackgroundPositionCss() {
        val html = """
            <html><body>
              <h1 id="gn">Page 3 Last Page Gallery</h1>
              <table class="ptt"><tr><td><a href="?p=0">&lt;</a></td><td><a href="?p=0">1</a></td><td><a href="?p=1">2</a></td><td class="ptds">3</td><td>&gt;</td></tr></table>
              <div id="gdt">
                <div class="gdtm"><div style="width:100px;height:140px;background-image:url(https://ehgt.org/sheet2.jpg);background-position:-300px -280px"><a href="https://e-hentai.org/s/cccc3333/100-41"><img src="https://ehgt.org/blank.gif" /></a></div></div>
              </div>
            </body></html>
        """.trimIndent()
        val fallback = EKentaiGalleryItem("100", "token00", "Fallback", "Misc", "", "")
        val details = EKentaiScraper.parseGalleryDetailsHtml(html, fallback)
        assertEquals(3, details.totalThumbPages)
        assertEquals(1, details.thumbnails.size)
        val thumb = details.thumbnails[0]
        assertEquals(41, thumb.pageNumber)
        assertTrue(thumb.isSpriteSheet)
        assertEquals("https://ehgt.org/sheet2.jpg", thumb.thumbUrl)
        assertEquals(300, thumb.spriteOffsetX)
        assertEquals(280, thumb.spriteOffsetY)
    }

    @Test
    fun parseImageViewerHtml_extractsNlFromFallbackOnclickAnchor() {
        val html = """
            <html><body>
              <div id="i3"><img id="img" src="https://hath.network/image/002.png" /></div>
              <div id="i6"><a href="#" onclick="return nl('99887-66554')">Reload broken image</a></div>
            </body></html>
        """.trimIndent()
        val resolved = EKentaiScraper.parseImageViewerHtml(html, "https://e-hentai.org/s/curr03/100-3")
        assertEquals("https://hath.network/image/002.png", resolved.imageUrl)
        assertEquals("99887-66554", resolved.nlToken)
    }

    @Test
    fun parseLoginFormAndErrorsAndUsername() {
        val loginHtml = """
            <html><body>
              <form action="https://forums.e-hentai.org/index.php?act=Login&amp;CODE=01" method="post">
                <input type="hidden" name="referer" value="https://e-hentai.org/?q=1369" />
                <input type="hidden" name="s" value="session_xyz" />
                <input type="text" name="UserName" />
                <input type="password" name="PassWord" />
              </form>
            </body></html>
        """.trimIndent()
        val fields = EKentaiScraper.parseLoginFormFields(loginHtml)
        assertEquals("https://e-hentai.org/?q=1369", fields["referer"])
        assertEquals("session_xyz", fields["s"])

        val errorHtml = """
            <html><body>
              <div class="errorwrap"><h4>Error</h4><p>Username or password incorrect</p></div>
            </body></html>
        """.trimIndent()
        assertEquals("Username or password incorrect", EKentaiScraper.extractLoginError(errorHtml))

        val captchaHtml = """<html><body><div class="cf-turnstile"></div></body></html>"""
        assertTrue(EKentaiScraper.isChallengeOrLoginCaptchaHtml(captchaHtml))

        val loggedInHtml = """
            <html><body>
              <div id="userlinks">Logged in as: <a href="showuser=12345">OtakuReader</a></div>
            </body></html>
        """.trimIndent()
        assertEquals("OtakuReader", EKentaiScraper.extractLoggedInUsername(loggedInHtml))
    }

    @Test
    fun accountSession_roundTripsCompactJsonAndSupabasePayload() {
        val session = EKentaiAccountSession(
            isLoggedIn = true,
            username = "OtakuReader",
            memberId = "12345",
            cookieHeader = "ipb_member_id=12345; ipb_pass_hash=hash999; igneous=ign777; sk=sk888",
            userAgent = "Mozilla/5.0",
            updatedAtMs = 1700000000000L
        )
        val json = session.toCompactJson()
        val restored = EKentaiAccountSession.fromJson(json)
        assertTrue(restored != null)
        assertTrue(restored!!.isLoggedIn)
        assertEquals("OtakuReader", restored.username)
        assertEquals("12345", restored.memberId)
        assertEquals("ipb_member_id=12345; ipb_pass_hash=hash999; igneous=ign777; sk=sk888", restored.cookieHeader)
        assertEquals("Mozilla/5.0", restored.userAgent)
        assertEquals(1700000000000L, restored.updatedAtMs)

        val updateBody = SupabaseSyncService.buildEKentaiSessionUpdateBody(json)
        assertTrue(updateBody.contains("ekentai_session"))
        assertTrue(updateBody.contains("OtakuReader"))
    }

    @Test
    fun buildFavoritesUrl_appliesCategorySearchAndSort() {
        val allUrl = EKentaiScraper.buildFavoritesUrl(
            favCat = null,
            query = "vanilla",
            sortMode = EKentaiFavoritesSortMode.POSTED_TIME
        )
        assertTrue(allUrl.startsWith("https://e-hentai.org/favorites.php"))
        assertTrue(allUrl.contains("favcat=all"))
        assertTrue(allUrl.contains("f_search=vanilla"))
        assertTrue(allUrl.contains("inline_set=fs_p"))

        val slotUrl = EKentaiScraper.buildFavoritesUrl(
            favCat = 3,
            query = "",
            sortMode = EKentaiFavoritesSortMode.FAVORITED_TIME
        )
        assertTrue(slotUrl.contains("favcat=3"))
        assertTrue(slotUrl.contains("inline_set=fs_f"))
    }

    @Test
    fun parseFavoritesHtml_extractsCategoriesNotesAndPagination() {
        val html = """
            <html><body>
              <div class="ido">
                <div class="fp" onclick="document.location='https://e-hentai.org/favorites.php?favcat=0'">
                  <div class="i" style="background-position:0px -2px"></div>
                  <div>14</div>
                  <div>Favorites 0</div>
                </div>
                <div class="fp" onclick="document.location='https://e-hentai.org/favorites.php?favcat=2'">
                  <div class="i" style="background-position:0px -40px"></div>
                  <div>5</div>
                  <div>Top Manga</div>
                </div>
                <table class="itg gltc">
                  <tr><th>Type</th><th>Published</th><th>Name</th><th>Uploader</th></tr>
                  <tr>
                    <td class="gl1c"><div class="cn">Manga</div></td>
                    <td class="gl2c">
                      <div class="glthumb"><img src="https://ehgt.org/t/fav1.jpg" /></div>
                      <div id="posted_777">2026-04-01</div>
                      <div class="i" style="background-position:0px -40px" title="Top Manga"></div>
                    </td>
                    <td class="gl3c">
                      <a href="https://e-hentai.org/g/777/aaaabbbb11/"><div class="glink">Favorited Manga Title</div></a>
                      <div id="favnote_777">Note: Great chapter 2</div>
                    </td>
                    <td class="gl4c"><a href="/uploader/u2">u2</a><div>32 pages</div></td>
                  </tr>
                </table>
                <a id="unext" href="https://e-hentai.org/favorites.php?favcat=all&amp;next=777">Next &gt;</a>
              </div>
            </body></html>
        """.trimIndent()

        val page = EKentaiScraper.parseFavoritesHtml(html)
        assertEquals(10, page.categories.size)
        assertEquals("Favorites 0", page.categories[0].name)
        assertEquals(14, page.categories[0].count)
        assertEquals("Top Manga", page.categories[2].name)
        assertEquals(5, page.categories[2].count)

        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals("777", item.gid)
        assertEquals(2, item.favCat)
        assertEquals("Great chapter 2", item.favNote)
        assertTrue(page.hasNextPage)
        assertEquals("777", page.nextCursor)
    }

    @Test
    fun parseFavoritePopupHtml_extractsSelectedCategoryAndNote() {
        val html = """
            <html><body>
              <form action="gallerypopups.php?gid=777&amp;t=aaaabbbb11&amp;act=addfav" method="post">
                <div><label><input type="radio" name="favcat" value="0" /> Favorites 0</label></div>
                <div><label><input type="radio" name="favcat" value="4" checked="checked" /> Best Art</label></div>
                <div><label><input type="radio" name="favcat" value="favdel" /> Remove from Favorites</label></div>
                <textarea name="favnote">Must reread later</textarea>
                <input type="submit" value="Apply Changes" />
              </form>
            </body></html>
        """.trimIndent()

        val popup = EKentaiScraper.parseFavoritePopupHtml(html, "777", "aaaabbbb11")
        assertTrue(popup.isFavorited)
        assertEquals(4, popup.selectedFavCat)
        assertEquals("Must reread later", popup.note)
        assertEquals("Best Art", popup.categories[4].name)
    }

    @Test
    fun parseCookieInput_supportsHeaderSemicolonMultilineAndQuotedValues() {
        val headerStyle = "Cookie: ipb_member_id=\"12345\"; ipb_pass_hash=abcdef123456; igneous='ign_xyz'"
        val parsedHeader = EKentaiScraper.parseCookieInput(headerStyle)
        assertEquals("12345", parsedHeader["ipb_member_id"])
        assertEquals("abcdef123456", parsedHeader["ipb_pass_hash"])
        assertEquals("ign_xyz", parsedHeader["igneous"])

        val multiline = "ipb_member_id: 98765\nipb_pass_hash=hash98765\nsk=sk123"
        val parsedMultiline = EKentaiScraper.parseCookieInput(multiline)
        assertEquals("98765", parsedMultiline["ipb_member_id"])
        assertEquals("hash98765", parsedMultiline["ipb_pass_hash"])
        assertEquals("sk123", parsedMultiline["sk"])
    }

    @Test
    fun parseLoginFormActionAndFields_extractsActionAndSubmitButton() {
        val html = """
            <html><body>
              <form action="/index.php?act=Login&amp;CODE=01" method="post">
                <input type="hidden" name="referer" value="https://forums.e-hentai.org/index.php" />
                <input type="hidden" name="b" value="" />
                <input type="text" name="UserName" />
                <input type="password" name="PassWord" />
                <input type="submit" name="submit" value="Log me in" />
              </form>
            </body></html>
        """.trimIndent()

        val action = EKentaiScraper.parseLoginFormAction(html)
        assertEquals("https://forums.e-hentai.org/index.php?act=Login&CODE=01", action)

        val fields = EKentaiScraper.parseLoginFormFields(html)
        assertEquals("https://forums.e-hentai.org/index.php", fields["referer"])
        assertEquals("Log me in", fields["submit"])
    }

    @Test
    fun loginFormCaptchaDetection_ignoresPassiveMentionWhenFormPresent() {
        val normalLoginHtml = """
            <html><body>
              <!-- captcha notice comment -->
              <form action="https://forums.e-hentai.org/index.php?act=Login&amp;CODE=01" method="post">
                <input type="text" name="UserName" />
                <input type="password" name="PassWord" />
              </form>
            </body></html>
        """.trimIndent()
        assertFalse(EKentaiScraper.isChallengeOrLoginCaptchaHtml(normalLoginHtml))
    }
}


