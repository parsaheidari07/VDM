package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.FormatUtils
import com.example.util.TorrentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches VDM`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("VDM", appName)
    }

    @Test
    fun `wildcard batch url expansion produces padded sequence`() {
        val urls = FormatUtils.expandBatchUrls("https://example.com/archive_[01-03].zip")
        assertEquals(
            listOf(
                "https://example.com/archive_01.zip",
                "https://example.com/archive_02.zip",
                "https://example.com/archive_03.zip"
            ),
            urls
        )
    }

    @Test
    fun `magnet uri parser extracts hash name and webseed`() {
        val magnet = "magnet:?xt=urn:btih:ABCDEF1234567890&dn=Sample.iso&ws=https://mirror.example.com/Sample.iso"
        val parsed = TorrentParser.parseMagnetUri(magnet)
        assertNotNull(parsed)
        assertEquals("ABCDEF1234567890", parsed?.infoHash)
        assertEquals("Sample.iso", parsed?.name)
        assertTrue(parsed?.webSeeds?.contains("https://mirror.example.com/Sample.iso") == true)
    }

    @Test
    fun `multi-link clipboard extractor separates multiple urls from mixed text`() {
        val copied = """
            Part 1: https://cdn.example.com/video1.mp4,
            Part 2: https://cdn.example.com/video2.mp4 https://cdn.example.com/archive.zip.
            Duplicate: https://cdn.example.com/video1.mp4
        """.trimIndent()
        val extracted = FormatUtils.extractUrlsFromText(copied)
        assertEquals(
            listOf(
                "https://cdn.example.com/video1.mp4",
                "https://cdn.example.com/video2.mp4",
                "https://cdn.example.com/archive.zip"
            ),
            extracted
        )
    }
}
