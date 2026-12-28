package com.company.noir

import com.company.noir.core.LiveTvParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTvParsersTest {

    @Test
    fun parsesM3uWithExtVlcOptHeaders() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="sun.in" tvg-logo="https://example.com/logo.png" group-title="Tamil",Sun TV HD
            #EXTVLCOPT:http-user-agent=NOIR-Agent
            https://example.com/live/suntv.m3u8
        """.trimIndent()

        val channels = LiveTvParsers.parseM3uPlaylist(m3u, playlistId = "test", defaultLanguage = "ta")
        assertEquals(1, channels.size)
        assertEquals("Sun TV HD", channels[0].name)
        assertTrue(channels[0].isTamil)
        assertEquals("NOIR-Agent", channels[0].headers["User-Agent"])
    }

    @Test
    fun parsesXmltvEpgProgramme() {
        val xml = """
            <tv>
              <programme start="20261228120000 +0000" stop="20261228130000 +0000" channel="sun.in">
                <title>Evening News</title>
                <desc>Live Tamil News</desc>
              </programme>
            </tv>
        """.trimIndent()

        val programs = LiveTvParsers.parseXmltvEpg(xml)
        assertEquals(1, programs.size)
        assertEquals("Evening News", programs[0].title)
        assertNotNull(programs[0].startEpochMs)
    }
}
