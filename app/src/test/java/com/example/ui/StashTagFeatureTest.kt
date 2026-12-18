package com.example.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.deserializeStashSceneFromNotification
import com.example.data.local.entity.serializeStashSceneForNotification
import com.example.network.StashDbApiService
import com.example.network.StashScene
import com.example.network.StashSceneSortMode
import com.example.ui.screens.mergeEnrichedSceneMetadata
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StashTagFeatureTest {

    @Test
    fun parseScenesJson_learnsTagsPerProviderWithoutCrossContamination() {
        val stashSceneArray = JSONArray().put(
            JSONObject().apply {
                put("id", "stash-scene-tag-1")
                put("title", "Stash Scene With Tags")
                put("tags", JSONArray().apply {
                    put(JSONObject().put("id", "stash-tag-42").put("name", "Outdoor"))
                    put(JSONObject().put("id", "stash-tag-99").put("name", "Lingerie"))
                })
            }
        )
        val javSceneArray = JSONArray().put(
            JSONObject().apply {
                put("id", "jav-scene-tag-1")
                put("title", "SONE-123 JAV Scene")
                put("code", "SONE-123")
                put("tags", JSONArray().apply {
                    put(JSONObject().put("id", "jav-tag-77").put("name", "Outdoor"))
                    put(JSONObject().put("id", "jav-tag-88").put("name", "Uniform"))
                })
            }
        )

        val stashParsed = StashDbApiService.parseScenesJson(stashSceneArray, isJavStash = false)
        val javParsed = StashDbApiService.parseScenesJson(javSceneArray, isJavStash = true)

        assertEquals(listOf("Outdoor", "Lingerie"), stashParsed.single().tagNames)
        assertEquals(listOf("Outdoor", "Uniform"), javParsed.single().tagNames)
        assertEquals("stash-tag-42", StashDbApiService.getCachedTagId("outdoor", isJavStash = false))
        assertEquals("jav-tag-77", StashDbApiService.getCachedTagId("OUTDOOR", isJavStash = true))
        assertNull(StashDbApiService.getCachedTagId("Uniform", isJavStash = false))
    }

    @Test
    fun buildTagSceneQueryInput_preservesTargetTagAndExcludesOtherTagsSafely() {
        val stashInput = StashDbApiService.buildTagSceneQueryInput(
            tagId = "tag-target",
            page = 2,
            perPage = 24,
            sortMode = StashSceneSortMode.POPULARITY
        )
        val stashTags = stashInput.getJSONObject("tags")
        assertEquals("INCLUDES", stashTags.getString("modifier"))
        assertEquals(listOf("tag-target"), List(stashTags.getJSONArray("value").length()) {
            stashTags.getJSONArray("value").getString(it)
        })
        assertFalse(stashTags.has("excludes"))
        assertEquals(2, stashInput.getInt("page"))
        assertEquals("POPULARITY", stashInput.getString("sort"))

        val javInput = StashDbApiService.buildTagSceneQueryInput(
            tagId = "tag-target",
            page = 1,
            perPage = 24,
            sortMode = StashSceneSortMode.RELEASE_DATE,
            excludedTagIdsForTagQuery = listOf("tag-target", "tag-vr", "tag-comp", "tag-vr"),
            includeExcludesFieldOnTags = true
        )
        val javTags = javInput.getJSONObject("tags")
        assertEquals("INCLUDES", javTags.getString("modifier"))
        val excludes = javTags.getJSONArray("excludes")
        assertEquals(listOf("tag-vr", "tag-comp"), List(excludes.length()) { excludes.getString(it) })
    }

    @Test
    fun mergeEnrichedSceneMetadata_andNotificationRoundTrip_preserveTagNames() {
        val enriched = StashScene(
            id = "scene-tag-rt-1",
            title = "Tagged Scene",
            studioId = "studio-1",
            studioName = "Studio One",
            tagNames = listOf("POV", "Redhead")
        )
        val sparse = StashScene(
            id = "scene-tag-rt-1",
            title = "Tagged Scene",
            tagNames = emptyList()
        )
        val merged = mergeEnrichedSceneMetadata(existing = enriched, incoming = sparse)
        assertEquals(listOf("POV", "Redhead"), merged.tagNames)

        val serialized = serializeStashSceneForNotification(enriched)
        val entity = NotificationEntity(
            id = "notif-tag-1",
            sourceType = "STUDIO",
            sourceId = "studio-1",
            sourceName = "Studio One",
            sceneId = "scene-tag-rt-1",
            sceneTitle = "Tagged Scene",
            sceneJson = serialized
        )
        val restored = deserializeStashSceneFromNotification(entity)
        assertEquals(listOf("POV", "Redhead"), restored.tagNames)
    }

    @Test
    fun openHomeCatalogTag_routesStashAndJavCorrectlyAndIgnoresUnsupportedSources() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MainViewModel(app)

        val stashScene = StashScene(
            id = "stash-s1",
            title = "StashDB Scene",
            coverUrl = "https://stashdb.org/images/cover.jpg",
            studioId = "st-1",
            studioName = "Vixen",
            tagNames = listOf("Glamour"),
            isJavStash = true // Deliberately stale flag on StashDB asset should route to StashDB
        )
        vm.openHomeCatalogTag(stashScene, "Glamour")
        val stashScreen = vm.screenState.value as ScreenState.HomeTag
        assertEquals("Glamour", stashScreen.tagName)
        assertFalse(stashScreen.isJavStash)

        val javScene = StashScene(
            id = "jav-s1",
            title = "SONE-200",
            code = "SONE-200",
            coverUrl = "https://javstash.org/images/cover.jpg",
            studioId = "jav-st-1",
            studioName = "S1 NO.1 STYLE",
            tagNames = listOf("Kimono"),
            isJavStash = true
        )
        vm.openHomeCatalogTag(javScene, "Kimono")
        val javScreen = vm.screenState.value as ScreenState.HomeTag
        assertEquals("Kimono", javScreen.tagName)
        assertTrue(javScreen.isJavStash)

        val sexMexScene = StashScene(
            id = "https://sexmex.xxx/tour/updates/Test.html",
            title = "SexMex Scene",
            studioId = "sexmex",
            studioName = "SexMex",
            tagNames = listOf("Latina")
        )
        vm.openHomeCatalogTag(sexMexScene, "Latina")
        // Remains on previous screen, never navigates for unsupported provider
        assertEquals(javScreen, vm.screenState.value)
    }
}
