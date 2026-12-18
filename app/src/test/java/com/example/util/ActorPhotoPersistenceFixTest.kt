package com.example.util

import android.util.Base64
import com.example.data.local.entity.ActorEntity
import com.example.data.util.ActorPhotoFraming
import com.example.data.util.CloudSyncSafetyEngine
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ActorPhotoPersistenceFixTest {

    private fun inflateEnvelopeJson(payload: String): JSONObject {
        val outer = JSONObject(payload)
        val compressed = Base64.decode(outer.getString("gz"), Base64.DEFAULT)
        val json = GZIPInputStream(ByteArrayInputStream(compressed)).use {
            it.bufferedReader(Charsets.UTF_8).readText()
        }
        return JSONObject(json)
    }

    private fun emptyBackup(actors: List<ActorEntity>): DecodedBackupData = DecodedBackupData(
        links = emptyList(),
        actors = actors,
        studios = emptyList(),
        bookmarkedIds = emptySet(),
        savedCatalogScenes = emptyList()
    )

    @Test
    fun codecRoundTrip_emitsUpDictionary_preservesFraming_andSanitizesNonFiniteFloats() {
        val actorValid = ActorEntity(
            id = "actor-1",
            stashDbId = "stash-1",
            name = "Valid Performer",
            imageUrl = "https://i.imgur.com/custom-portrait.jpg",
            originalImageUrl = "https://stashdb.org/images/default-1.jpg",
            imagePositionX = 24.5f,
            imagePositionY = 61.2f,
            imageZoom = 1.85f,
            createdAt = 1_700_000_000_000L
        )
        val actorCorruptFraming = ActorEntity(
            id = "actor-2",
            name = "Corrupt Framing",
            imageUrl = "https://stashdb.org/images/default-2.jpg",
            originalImageUrl = "https://stashdb.org/images/default-2.jpg",
            imagePositionX = Float.NaN,
            imagePositionY = Float.POSITIVE_INFINITY,
            imageZoom = Float.NEGATIVE_INFINITY,
            createdAt = 1_700_000_001_000L
        )

        val encoded = CloudBackupCodec.encode(
            links = emptyList(),
            actors = listOf(actorValid, actorCorruptFraming),
            studios = emptyList(),
            bookmarkedIds = emptySet(),
            savedCatalogScenes = emptyList(),
            compress = true
        )

        val inflatedRoot = inflateEnvelopeJson(encoded.payload)
        val upArray = inflatedRoot.optJSONArray("up")
        assertNotNull("v4 payloads must embed explicit `up` prefix dictionary", upArray)
        assertTrue(upArray!!.length() >= 39)
        assertEquals("https://stashdb.org/images/", upArray.getString(0))
        assertEquals("https://", upArray.getString(37))
        assertEquals("http://", upArray.getString(38))

        val decoded = CloudBackupCodec.decode(encoded.payload).getOrThrow()
        assertEquals(2, decoded.actors.size)

        val decodedValid = decoded.actors.first { it.id == "actor-1" }
        assertEquals("https://i.imgur.com/custom-portrait.jpg", decodedValid.imageUrl)
        assertEquals("https://stashdb.org/images/default-1.jpg", decodedValid.originalImageUrl)
        assertEquals(24.5f, decodedValid.imagePositionX, 0.05f)
        assertEquals(61.2f, decodedValid.imagePositionY, 0.05f)
        assertEquals(1.85f, decodedValid.imageZoom, 0.01f)

        val decodedCorrupt = decoded.actors.first { it.id == "actor-2" }
        assertEquals(50f, decodedCorrupt.imagePositionX, 0.001f)
        assertEquals(0f, decodedCorrupt.imagePositionY, 0.001f)
        assertEquals(1.0f, decodedCorrupt.imageZoom, 0.001f)
    }

    @Test
    fun codecDecode_preservesLegacyActorIdFieldAndSanitizesBadCompactFraming() {
        val raw = JSONObject().apply {
            put("v", 4)
            put(
                "a",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", "legacy-actor-id-42")
                        put("n", "Legacy Actor")
                        put("im", "~0~legacy.jpg")
                        put("px", "not-a-number")
                        put("py", 250.0)
                        put("pz", 0.1)
                    }
                )
            )
        }.toString()

        val decoded = CloudBackupCodec.decode(raw).getOrThrow()
        assertEquals(1, decoded.actors.size)
        val actor = decoded.actors.single()
        assertEquals("legacy-actor-id-42", actor.id)
        assertEquals("https://stashdb.org/images/legacy.jpg", actor.imageUrl)
        assertEquals(50f, actor.imagePositionX, 0.001f)
        assertEquals(100f, actor.imagePositionY, 0.001f)
        assertEquals(1.0f, actor.imageZoom, 0.001f)
    }

    @Test
    fun codecDecode_preManhwaV4WithoutUp_recoversExternalHttpsUrlsAndFraming() {
        // Pre-manhwa v4 table (38 entries): ~35~ = magnet:, ~36~ = https://, ~37~ = http://, ~38~ = dup[0]
        val raw = JSONObject().apply {
            put("v", 4)
            put("dup", JSONArray().put("https://cdn.example.net/portraits/"))
            put(
                "a",
                JSONArray()
                    .put(
                        JSONObject().apply {
                            put("i", "a-custom")
                            put("n", "Custom External")
                            put("im", "~36~i.imgur.com/custom.jpg")
                            put("oi", "~0~orig.jpg")
                            put("px", 33.0)
                            put("py", 18.0)
                            put("pz", 2.1)
                        }
                    )
                    .put(
                        JSONObject().apply {
                            put("i", "a-stash")
                            put("n", "Stash Portrait")
                            put("im", "~0~stash.jpg")
                        }
                    )
                    .put(
                        JSONObject().apply {
                            put("i", "a-dup")
                            put("n", "Dup Portrait")
                            put("im", "~38~alice.jpg")
                        }
                    )
            )
        }.toString()

        val decoded = CloudBackupCodec.decode(raw).getOrThrow()
        assertEquals(3, decoded.actors.size)

        val custom = decoded.actors.first { it.id == "a-custom" }
        assertEquals("https://i.imgur.com/custom.jpg", custom.imageUrl)
        assertEquals("https://stashdb.org/images/orig.jpg", custom.originalImageUrl)
        assertEquals(33f, custom.imagePositionX, 0.01f)
        assertEquals(18f, custom.imagePositionY, 0.01f)
        assertEquals(2.1f, custom.imageZoom, 0.01f)

        assertEquals("https://stashdb.org/images/stash.jpg", decoded.actors.first { it.id == "a-stash" }.imageUrl)
        assertEquals("https://cdn.example.net/portraits/alice.jpg", decoded.actors.first { it.id == "a-dup" }.imageUrl)
    }

    @Test
    fun codecDecode_pre4db2V4WithoutUp_recoversExternalUrlsAndSocialHandles() {
        // Pre-4db2 v4 table (25 entries): ~18~ = instagram, ~20~ = x.com, ~21~ = onlyfans, ~23~ = https://
        val raw = JSONObject().apply {
            put("v", 4)
            put(
                "a",
                JSONArray().put(
                    JSONObject().apply {
                        put("i", "a-old")
                        put("n", "Alice")
                        put("im", "~23~i.pixhost.to/thumbs/a.jpg")
                        put("ig", "~18~alice")
                        put("tw", "~20~alice")
                        put("of", "~21~alice")
                        put("px", 62.5)
                        put("py", 12.5)
                        put("pz", 1.5)
                    }
                )
            )
        }.toString()

        val decoded = CloudBackupCodec.decode(raw).getOrThrow()
        val alice = decoded.actors.single()
        assertEquals("https://i.pixhost.to/thumbs/a.jpg", alice.imageUrl)
        assertEquals("https://www.instagram.com/alice", alice.instagramUrl)
        assertEquals("https://x.com/alice", alice.twitterUrl)
        assertEquals("https://onlyfans.com/alice", alice.onlyFansUrl)
        assertEquals(62.5f, alice.imagePositionX, 0.01f)
        assertEquals(12.5f, alice.imagePositionY, 0.01f)
        assertEquals(1.5f, alice.imageZoom, 0.01f)
    }

    @Test
    fun codecDecode_currentV4WithoutUp_decodesHttpsAndMagnetProperly() {
        // Current v4 table (39 entries): ~36~ = magnet:, ~37~ = https://
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val raw = JSONObject().apply {
            put("v", 4)
            put(
                "a",
                JSONArray().put(
                    JSONObject().apply {
                        put("i", "a-new")
                        put("n", "New Performer")
                        put("im", "~37~i.imgur.com/new.jpg")
                    }
                )
            )
            put(
                "l",
                JSONArray().put(
                    JSONObject().apply {
                        put("i", "l-1")
                        put("t", "Scene")
                        put("mh", "~36~$hash")
                    }
                )
            )
        }.toString()

        val decoded = CloudBackupCodec.decode(raw).getOrThrow()
        assertEquals("https://i.imgur.com/new.jpg", decoded.actors.single().imageUrl)
        assertEquals("magnet:?xt=urn:btih:$hash", decoded.links.single().magnet)
    }

    @Test
    fun smartMerge_isolatesJavStashAndConflictingStashDbIdsWithSameName() {
        val localStd = ActorEntity(
            id = "local-std",
            stashDbId = "stash-uuid-1",
            name = "Mina",
            imageUrl = "https://stashdb.org/images/mina-std.jpg",
            originalImageUrl = "https://stashdb.org/images/mina-std.jpg",
            imagePositionX = 20f,
            imageZoom = 1.4f,
            isJavStash = false
        )
        val remoteJav = ActorEntity(
            id = "remote-jav",
            stashDbId = "jav-uuid-1",
            name = "Mina",
            imageUrl = "https://javstash.org/images/mina-jav.jpg",
            originalImageUrl = "https://javstash.org/images/mina-jav.jpg",
            imagePositionX = 80f,
            imageZoom = 2.0f,
            isJavStash = true
        )
        val remoteOtherStd = ActorEntity(
            id = "remote-std-2",
            stashDbId = "stash-uuid-2",
            name = "Mina",
            imageUrl = "https://stashdb.org/images/mina-other.jpg",
            originalImageUrl = "https://stashdb.org/images/mina-other.jpg",
            imagePositionX = 40f,
            imageZoom = 1.2f,
            isJavStash = false
        )

        val merged = CloudSyncSafetyEngine.smartMergeBackup(
            local = emptyBackup(listOf(localStd)),
            remote = emptyBackup(listOf(remoteJav, remoteOtherStd)),
            preferCloudSettingsWhenLocalUnchanged = true
        ).mergedData

        assertEquals(3, merged.actors.size)
        val outStd = merged.actors.first { it.stashDbId == "stash-uuid-1" }
        val outJav = merged.actors.first { it.stashDbId == "jav-uuid-1" }
        val outOther = merged.actors.first { it.stashDbId == "stash-uuid-2" }

        assertEquals("https://stashdb.org/images/mina-std.jpg", outStd.imageUrl)
        assertEquals(20f, outStd.imagePositionX, 0.01f)
        assertFalse(outStd.isJavStash)

        assertEquals("https://javstash.org/images/mina-jav.jpg", outJav.imageUrl)
        assertEquals(80f, outJav.imagePositionX, 0.01f)
        assertTrue(outJav.isJavStash)

        assertEquals("https://stashdb.org/images/mina-other.jpg", outOther.imageUrl)
        assertEquals(40f, outOther.imagePositionX, 0.01f)
    }

    @Test
    fun smartMerge_preservesCustomPhotoOverDefaultPhotoRegardlessOfPreferenceFlag() {
        val defaultUrl = "https://stashdb.org/images/orig.jpg"
        val customUrl = "https://i.imgur.com/picked-custom.jpg"

        val localCustom = ActorEntity(
            id = "actor-shared",
            stashDbId = "stash-shared",
            name = "Elena",
            imageUrl = customUrl,
            originalImageUrl = defaultUrl,
            imagePositionX = 50f,
            imagePositionY = 0f,
            imageZoom = 1.0f
        )
        val remoteDefault = ActorEntity(
            id = "actor-shared",
            stashDbId = "stash-shared",
            name = "Elena",
            imageUrl = defaultUrl,
            originalImageUrl = defaultUrl,
            imagePositionX = 50f,
            imagePositionY = 0f,
            imageZoom = 1.0f
        )

        val mergedPreferCloud = CloudSyncSafetyEngine.smartMergeBackup(
            local = emptyBackup(listOf(localCustom)),
            remote = emptyBackup(listOf(remoteDefault)),
            preferCloudSettingsWhenLocalUnchanged = true
        ).mergedData
        assertEquals(1, mergedPreferCloud.actors.size)
        assertEquals(customUrl, mergedPreferCloud.actors.single().imageUrl)
        assertEquals(defaultUrl, mergedPreferCloud.actors.single().originalImageUrl)

        val mergedPreferLocal = CloudSyncSafetyEngine.smartMergeBackup(
            local = emptyBackup(listOf(remoteDefault)),
            remote = emptyBackup(listOf(localCustom)),
            preferCloudSettingsWhenLocalUnchanged = false
        ).mergedData
        assertEquals(1, mergedPreferLocal.actors.size)
        assertEquals(customUrl, mergedPreferLocal.actors.single().imageUrl)
        assertEquals(defaultUrl, mergedPreferLocal.actors.single().originalImageUrl)
    }

    @Test
    fun defaultRefererForImageUrl_matchesHotlinkProtectedHostsOnly() {
        assertEquals(
            "https://sexmex.xxx/",
            ProfileImageOptimizer.defaultRefererForImageUrl("https://sexmex.xxx/tour/updates/a.jpg")
        )
        assertEquals(
            "https://xhamster.com/",
            ProfileImageOptimizer.defaultRefererForImageUrl("https://thumb-p0.xhcdn.com/a/b.jpg")
        )
        assertEquals(
            "https://www.pornhub.com/",
            ProfileImageOptimizer.defaultRefererForImageUrl("https://ei.phncdn.com/videos/123.jpg")
        )
        assertEquals(
            "https://pixhost.to/",
            ProfileImageOptimizer.defaultRefererForImageUrl("https://i.pixhost.to/thumbs/1/2.jpg")
        )
        assertNull(
            ProfileImageOptimizer.defaultRefererForImageUrl("https://stashdb.org/images/abc.jpg")
        )
    }

    @Test
    fun actorPhotoFraming_handlesNaNAndInfinitySafely() {
        val actor = ActorEntity(
            id = "bad",
            name = "Bad",
            imageUrl = "https://stashdb.org/images/x.jpg",
            imagePositionX = Float.NaN,
            imagePositionY = Float.POSITIVE_INFINITY,
            imageZoom = Float.NaN
        )
        val resolved = ActorPhotoFraming.resolveFraming(actor)
        assertEquals(50f, resolved.posX, 0.001f)
        assertEquals(0f, resolved.posY, 0.001f)
        assertEquals(1.0f, resolved.zoom, 0.001f)
        assertTrue(resolved.biasX.isFinite())
        assertTrue(resolved.biasY.isFinite())

        val sig = ActorPhotoFraming.framingCacheSignature(
            "https://stashdb.org/images/x.jpg",
            Float.NaN,
            Float.NEGATIVE_INFINITY,
            Float.POSITIVE_INFINITY
        )
        assertEquals("https://stashdb.org/images/x.jpg|500|0|100", sig)

        val crop = ActorPhotoFraming.computeFullHdCropRect(
            sourceWidth = 1920,
            sourceHeight = 1080,
            posX = Float.NaN,
            posY = Float.POSITIVE_INFINITY,
            zoom = Float.NaN
        )
        assertTrue(crop.width > 0 && crop.height > 0)
        assertEquals(crop.width, crop.height)
        assertTrue(crop.residualBiasX.isFinite() && crop.residualBiasY.isFinite())
    }

    @Test
    fun adjustPhoto_cloudUploadAndRestoreRoundTripPreservesFramingAndUrls() {
        val originalUrl = "https://stashdb.org/images/original-portrait.jpg"
        val customUrl = "https://stashdb.org/images/custom-alternate.jpg"
        val editedActor = ActorEntity(
            id = "actor-custom-1",
            stashDbId = "stash-uuid-1",
            name = "Test Performer",
            imageUrl = customUrl,
            originalImageUrl = originalUrl,
            imagePositionX = 27.5f,
            imagePositionY = 64.0f,
            imageZoom = 2.15f,
            isJavStash = false,
            createdAt = 1_700_000_000_000L
        )

        val encoded = CloudBackupCodec.encode(
            links = emptyList(),
            actors = listOf(editedActor),
            studios = emptyList(),
            bookmarkedIds = emptySet(),
            savedCatalogScenes = emptyList(),
            compress = true
        )
        val decoded = CloudBackupCodec.decode(encoded.payload).getOrThrow()
        assertEquals(1, decoded.actors.size)
        val restored = decoded.actors.single()
        assertEquals(customUrl, restored.imageUrl)
        assertEquals(originalUrl, restored.originalImageUrl)
        assertEquals(27.5f, restored.imagePositionX, 0.01f)
        assertEquals(64.0f, restored.imagePositionY, 0.01f)
        assertEquals(2.15f, restored.imageZoom, 0.01f)

        // Fresh install restore merge against untouched local default preserves cloud Adjust Photo state
        val untouchedLocal = editedActor.copy(
            imageUrl = originalUrl,
            originalImageUrl = originalUrl,
            imagePositionX = 50f,
            imagePositionY = 0f,
            imageZoom = 1.0f
        )
        val merged = CloudSyncSafetyEngine.smartMergeBackup(
            local = DecodedBackupData(
                links = emptyList(),
                actors = listOf(untouchedLocal),
                studios = emptyList(),
                bookmarkedIds = emptySet(),
                savedCatalogScenes = emptyList()
            ),
            remote = decoded,
            preferCloudSettingsWhenLocalUnchanged = true
        ).mergedData
        val mergedActor = merged.actors.single()
        assertEquals(customUrl, mergedActor.imageUrl)
        assertEquals(originalUrl, mergedActor.originalImageUrl)
        assertEquals(27.5f, mergedActor.imagePositionX, 0.01f)
        assertEquals(64.0f, mergedActor.imagePositionY, 0.01f)
        assertEquals(2.15f, mergedActor.imageZoom, 0.01f)
    }
}
