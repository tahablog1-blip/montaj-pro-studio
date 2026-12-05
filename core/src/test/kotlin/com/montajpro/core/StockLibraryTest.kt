package com.montajpro.core

import com.montajpro.core.library.NasaLibrary
import com.montajpro.core.library.Openverse
import com.montajpro.core.library.StockCredit
import com.montajpro.core.library.StockCredits
import com.montajpro.core.library.StockFiles
import com.montajpro.core.library.StockProvider
import com.montajpro.core.library.StockSuggestion
import com.montajpro.core.library.StockType
import com.montajpro.core.library.StockUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockLibraryTest {

    // Shaped after Openverse's serializers (api/api/serializers in WordPress/openverse).
    private val openverseAudio = """
        {"result_count": 41, "page_count": 3, "page_size": 20, "page": 1, "results": [
          {"id": "a1", "title": "Rain on a roof", "creator": "sam", "license": "by", "license_version": "4.0",
           "license_url": "https://creativecommons.org/licenses/by/4.0/",
           "url": "https://cdn.freesound.org/previews/1/1-hq.mp3",
           "foreign_landing_url": "https://freesound.org/s/1", "duration": 12500, "filetype": "mp3",
           "thumbnail": null, "attribution": "\"Rain on a roof\" by sam is licensed under CC BY 4.0.", "mature": false},
          {"id": "a2", "title": "Drops", "creator": "", "license": "cc0", "license_version": "1.0",
           "license_url": "http://creativecommons.org/publicdomain/zero/1.0/",
           "url": "http://example.org/a folder/drops.ogg", "duration": 3000},
          {"id": "a3", "title": "No address", "license": "by", "license_version": "4.0"},
          {"id": "a4", "title": "Unknown terms", "license": "mystery", "url": "https://example.org/x.mp3"},
          {"id": "a5", "title": "Local file", "license": "cc0", "url": "file:///data/data/x"}
        ]}
    """

    private val nasaSearch = """
        {"collection": {"version": "1.1", "href": "x", "metadata": {"total_hits": 40},
          "links": [{"rel": "next", "prompt": "Next", "href": "x"}],
          "items": [
            {"href": "https://images-assets.nasa.gov/video/Launch Day 1/collection.json",
             "data": [{"nasa_id": "Launch Day 1", "title": "Launch Day", "media_type": "video", "center": "KSC"}],
             "links": [
               {"href": "https://images-assets.nasa.gov/video/Launch Day 1/Launch Day 1~large.jpg", "rel": "alternate", "render": "image"},
               {"href": "https://images-assets.nasa.gov/video/Launch Day 1/Launch Day 1~thumb.jpg", "rel": "preview", "render": "image"},
               {"href": "https://images-assets.nasa.gov/video/Launch Day 1/Launch Day 1.srt", "rel": "captions"}]},
            {"href": "https://images-assets.nasa.gov/video/b/collection.json",
             "data": [{"nasa_id": "b", "title": "Pad", "media_type": "video", "photographer": "NASA/Bill Ingalls"}]},
            {"href": "https://images-assets.nasa.gov/video/c/collection.json", "data": []}
          ]}}
    """

    @Test
    fun openverseSearchAsksOnlyForFilesThatMayBeEdited() {
        val strict = Openverse.searchUrl("rain & wind", StockType.SOUND, 2, commercialOnly = true)
        assertTrue(strict.startsWith("https://api.openverse.org/v1/audio/?q=rain%20%26%20wind&page=2&page_size=20"))
        assertTrue(strict.contains("license_type=commercial%2Cmodification"))
        // Freesound has no categories, so the sound shelf names the source.
        assertTrue(strict.contains("source=freesound"))
        assertFalse(strict.contains("category="))
        val open = Openverse.searchUrl("sea", StockType.PHOTO, 1, commercialOnly = false)
        assertTrue(open.startsWith("https://api.openverse.org/v1/images/?"))
        assertTrue(open.contains("license_type=modification"))
        assertFalse(open.contains("category="))
        assertTrue(Openverse.searchUrl("x", StockType.MUSIC, 1, true).contains("category=music"))
    }

    @Test
    fun arabicSearchWordsAreEncodedAsUtf8() {
        assertEquals("%D9%85%D8%B7%D8%B1", StockUrls.encode("مطر"))
    }

    @Test
    fun openverseAnswerKeepsOnlyUsableEntries() {
        val page = Openverse.parse(openverseAudio, StockType.SOUND)
        assertEquals(listOf("a1", "a2"), page.items.map { it.id })
        assertTrue(page.hasMore)
        val first = page.items[0]
        assertEquals(12500, first.durationMs)
        assertEquals("CC BY 4.0", first.license.label)
        assertTrue(first.license.attributionRequired)
        assertTrue(first.license.commercialAllowed)
        assertNull(first.thumbnailUrl)
        val second = page.items[1]
        assertEquals("CC0", second.license.label)
        assertFalse(second.license.attributionRequired)
        assertEquals("https://example.org/a%20folder/drops.ogg", second.fileUrl)
        // Without a landing page the file's own address is kept as the source.
        assertEquals(second.fileUrl, second.sourcePage)
    }

    @Test
    fun licenseConditionsFollowTheirCodes() {
        val strictest = Openverse.license("by-nc-sa", "2.0", "https://x.org/l")!!
        assertFalse(strictest.commercialAllowed)
        assertTrue(strictest.modificationAllowed)
        assertTrue(strictest.shareAlike)
        assertFalse(Openverse.license("by-nd", "4.0", "")!!.modificationAllowed)
        assertFalse(Openverse.license("pdm", "", "")!!.attributionRequired)
        assertNull(Openverse.license("all-rights-reserved", "", ""))
    }

    @Test
    fun picturesThatCannotBeEditedAreLeftOut() {
        val json = """{"page":1,"page_count":1,"results":[
          {"id":"s","license":"cc0","url":"https://x.org/a.svg","filetype":"svg"},
          {"id":"j","license":"cc0","url":"https://x.org/a.jpg","width":4000,"height":3000}]}"""
        val page = Openverse.parse(json, StockType.PHOTO)
        assertEquals(listOf("j"), page.items.map { it.id })
        assertFalse(page.hasMore)
        assertEquals(4000, page.items[0].width)
    }

    @Test
    fun nasaAnswerNamesTheOwnerAndAThumbnail() {
        val page = NasaLibrary.parse(nasaSearch, StockType.VIDEO, 1)
        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
        val first = page.items[0]
        assertEquals("NASA/KSC", first.creator)
        assertEquals("https://images-assets.nasa.gov/video/Launch%20Day%201/collection.json", first.manifestUrl)
        assertTrue(first.thumbnailUrl!!.endsWith("~thumb.jpg"))
        assertNull(first.fileUrl)
        assertEquals("https://images.nasa.gov/details/Launch%20Day%201", first.sourcePage)
        assertEquals("NASA/Bill Ingalls", page.items[1].creator)
        assertTrue(
            NasaLibrary.searchUrl("moon", StockType.SOUND, 1)
                .startsWith("https://images-api.nasa.gov/search?q=moon&media_type=audio"),
        )
    }

    @Test
    fun nasaRenditionsAreChosenForAPhone() {
        val manifest = NasaLibrary.parseManifest(
            """["http://images-assets.nasa.gov/video/a b/a b~orig.mov",
                "http://images-assets.nasa.gov/video/a b/a b~orig.mp4",
                "http://images-assets.nasa.gov/video/a b/a b~large.mp4",
                "http://images-assets.nasa.gov/video/a b/a b~medium.mp4",
                "http://images-assets.nasa.gov/video/a b/a b~mobile.mp4",
                "http://images-assets.nasa.gov/video/a b/a b~thumb.jpg",
                "http://images-assets.nasa.gov/video/a b/metadata.json"]""",
        )
        assertEquals(
            "https://images-assets.nasa.gov/video/a%20b/a%20b~medium.mp4",
            NasaLibrary.downloadFile(manifest, StockType.VIDEO),
        )
        assertTrue(NasaLibrary.previewFile(manifest, StockType.VIDEO)!!.endsWith("~mobile.mp4"))
        val sound = listOf("https://x/a~orig.wav", "https://x/a~128k.m4a", "https://x/metadata.json")
        assertEquals("https://x/a~128k.m4a", NasaLibrary.downloadFile(sound, StockType.SOUND))
        // Only a format the timeline cannot play: nothing is offered.
        assertNull(NasaLibrary.downloadFile(listOf("https://x/a~orig.tif"), StockType.PHOTO))
    }

    @Test
    fun nasaAssetDocumentIsReadToo() {
        val wrapped = """{"collection":{"items":[{"href":"http://x.org/a~orig.jpg"},{"href":"nonsense"}]}}"""
        assertEquals(listOf("https://x.org/a~orig.jpg"), NasaLibrary.parseManifest(wrapped))
    }

    @Test
    fun downloadsAreSavedByWhatTheServerSendsBack() {
        assertEquals("mp3" to "audio/mpeg", StockFiles.format("audio/mpeg", "https://x/y", StockType.SOUND))
        assertEquals("jpg" to "image/jpeg", StockFiles.format(null, "https://x/y.JPG?size=big", StockType.PHOTO))
        assertEquals(
            "mp4" to "video/mp4",
            StockFiles.format("binary/octet-stream", "https://x/y~medium.mp4", StockType.VIDEO),
        )
        // An error page, and a picture where a sound was expected.
        assertNull(StockFiles.format("text/html; charset=utf-8", "https://x/y.mp3", StockType.SOUND))
        assertNull(StockFiles.format("image/png", "https://x/y.png", StockType.MUSIC))
    }

    @Test
    fun fileNamesAreSafeAndKeepArabic() {
        assertEquals("مطر على السطح_abc12345.mp3", StockFiles.name("مطر على/السطح?", "mp3", "id-abc12345"))
        assertEquals("montaj.jpg", StockFiles.name("///", "jpg", ""))
        assertTrue(StockFiles.name("x".repeat(300), "mp4", "1").length < 80)
    }

    @Test
    fun creditsSurviveAndNameOnlyWhatAProjectUses() {
        val items = Openverse.parse(openverseAudio, StockType.SOUND).items
        val owed = StockCredit.of(items[0], "content://media/1", 100)
        val free = StockCredit.of(items[1], "content://media/2", 200)
        val read = StockCredits.read(StockCredits.write(listOf(owed, free)))
        assertEquals(listOf(owed, free), read)

        val text = StockCredits.textFor(listOf("content://media/1", "content://media/2", "content://media/9"), read)
        assertEquals("\"Rain on a roof\" by sam is licensed under CC BY 4.0.\nhttps://freesound.org/s/1", text)
        assertEquals("", StockCredits.textFor(listOf("content://media/2"), read))
        assertEquals(2, StockCredits.usedBy(listOf("content://media/1", "content://media/2"), read).size)
        assertEquals(emptyList<StockCredit>(), StockCredits.read("not json"))

        // A service without its own credit line still yields title, author and license.
        val nasa = StockCredit.of(NasaLibrary.parse(nasaSearch, StockType.VIDEO, 1).items[1], "u", 1)
        assertTrue(nasa.text().startsWith("\"Pad\" by NASA/Bill Ingalls — NASA media guidelines (https://www.nasa.gov/"))
    }

    @Test
    fun everyShelfHasAServiceAndReadySearches() {
        StockType.entries.forEach { type ->
            assertTrue(type.name, StockProvider.entries.any { type in it.types })
            assertTrue(type.name, StockSuggestion.forType(type).isNotEmpty())
        }
        // Openverse has no video, so that shelf is NASA's alone.
        assertEquals(listOf(StockProvider.NASA), StockProvider.entries.filter { StockType.VIDEO in it.types })
    }
}
