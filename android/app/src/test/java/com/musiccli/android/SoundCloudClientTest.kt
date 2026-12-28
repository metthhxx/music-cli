package com.musiccli.android

import com.musiccli.android.sources.SoundCloudClient
import com.musiccli.android.sources.SourcePlaylist
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SoundCloudClientTest {
    @Test fun trackUsesFullDurationAndReplacesArtworkSize() {
        val track = requireNotNull(SoundCloudClient.parseTrack(JSONObject("""
            {"id": 987654, "title": "Midnight Drive", "full_duration": 225000, "duration": 215000,
             "artwork_url": "https://i1.sndcdn.com/art-large.jpg",
             "user": {"username": "SynthArtist", "avatar_url": "https://i1.sndcdn.com/avatar-large.jpg"}}
        """)))
        assertEquals("987654", track.id)
        assertEquals("Midnight Drive", track.title)
        assertEquals("SynthArtist", track.artist)
        assertEquals(225_000L, track.durationMs)
        assertEquals("https://i1.sndcdn.com/art-t500x500.jpg", track.artwork)
        assertTrue(track.available)
    }

    @Test fun trackFallsBackToDurationAndAvatarAndMarksBlocked() {
        val track = requireNotNull(SoundCloudClient.parseTrack(JSONObject("""
            {"id": "42", "title": "Fallback", "duration": 180000,
             "user": {"username": "Artist", "avatar_url": "https://i1.sndcdn.com/avatar-large.jpg"}}
        """)))
        assertEquals(180_000L, track.durationMs)
        assertEquals("https://i1.sndcdn.com/avatar-t500x500.jpg", track.artwork)
        assertTrue(track.available)

        val blocked = requireNotNull(SoundCloudClient.parseTrack(JSONObject("""
            {"id": 43, "title": "Blocked", "access": "blocked", "user": {"username": "A"}}
        """)))
        assertFalse(blocked.available)
        assertNull(blocked.durationMs)
        assertNull(SoundCloudClient.parseTrack(JSONObject("""{"id": 44, "title": " "}""")))
    }

    @Test fun playlistParsesAndMergesWithoutDuplicates() {
        val pl = requireNotNull(SoundCloudClient.parsePlaylist(JSONObject("""
            {"id": 555, "title": "Late Night Mix", "track_count": 12, "user": {"username": "Curator"}}
        """)))
        assertEquals(SourcePlaylist("555", "Late Night Mix"), pl)
        assertNull(SoundCloudClient.parsePlaylist(JSONObject("""{"id": 1, "title": ""}""")))

        val merged = SoundCloudClient.mergePlaylists(
            listOf(SourcePlaylist("1", "Own"), SourcePlaylist("2", "Second")),
            listOf(SourcePlaylist("2", "Second liked"), SourcePlaylist("3", "Liked")),
        )
        assertEquals(listOf("1", "2", "3"), merged.map { it.id })
        assertEquals("Second", merged[1].title)
    }

    @Test fun transcodingPrefersProgressiveMp3ThenHls() {
        val track = JSONObject("""
            {"media": {"transcodings": [
                {"url": "https://api-v2.soundcloud.com/media/hls-enc",
                 "format": {"protocol": "ctr-encrypted-hls", "mime_type": "audio/mp4"}},
                {"url": "https://api-v2.soundcloud.com/media/hls-mp3",
                 "format": {"protocol": "hls", "mime_type": "audio/mpeg"}},
                {"url": "https://api-v2.soundcloud.com/media/hls-m4a",
                 "format": {"protocol": "hls", "mime_type": "audio/mp4"}},
                {"url": "https://api-v2.soundcloud.com/media/prog-m4a",
                 "format": {"protocol": "progressive", "mime_type": "audio/mp4"}},
                {"url": "https://api-v2.soundcloud.com/media/prog-mp3",
                 "format": {"protocol": "progressive", "mime_type": "audio/mpeg"}},
                {"url": "https://api-v2.soundcloud.com/media/snipped",
                 "snipped": true, "format": {"protocol": "progressive", "mime_type": "audio/mpeg"}}
            ]}}
        """)
        val candidates = SoundCloudClient.streamCandidates(track)
        assertEquals(listOf("progressive", "progressive", "hls", "hls"), candidates.map { it.protocol })
        assertEquals(listOf("mp3", "m4a", "mp3", "m4a"), candidates.map { it.ext })
        assertEquals("https://api-v2.soundcloud.com/media/prog-mp3", candidates[0].url)
        assertTrue(candidates.none { "snipped" in it.url || "encrypted" in it.url })
    }

    @Test fun extractsClientIdFromHtmlAndAssetScripts() {
        val js = """foo({client_id:"AbCdEf0123456789AbCdEf0123456789"})"""
        assertEquals("AbCdEf0123456789AbCdEf0123456789", SoundCloudClient.findClientId(js))
        val html = """<script src="https://a-v2.sndcdn.com/assets/0-1234abcd.js"></script>
            <script src="https://a-v2.sndcdn.com/assets/1-deadbeef.js"></script>"""
        assertEquals(
            listOf(
                "https://a-v2.sndcdn.com/assets/0-1234abcd.js",
                "https://a-v2.sndcdn.com/assets/1-deadbeef.js",
            ),
            SoundCloudClient.extractAssetScripts(html),
        )
        assertNull(SoundCloudClient.findClientId("""client_id="short""""))
    }

    @Test fun nextHrefAcceptsOnlyTrustedApiAndLikesParseTrack() {
        val page = JSONObject("""
            {"collection": [
                {"track": {"id": 11, "title": "First", "duration": 1200, "user": {"username": "A"}}},
                {"track": {"id": 12, "title": "Second", "full_duration": 1600, "user": {"username": "B"}}}
            ], "next_href": "https://api-v2.soundcloud.com/users/1/likes?cursor=abc"}
        """)
        assertEquals(listOf("11", "12"), SoundCloudClient.parseLikeTracks(page).map { it.id })
        assertEquals("https://api-v2.soundcloud.com/users/1/likes?cursor=abc", SoundCloudClient.nextHref(page))
        for (bad in listOf(
            "https://api-v2.soundcloud.com.attacker.test/likes",
            "https://other.test@api-v2.soundcloud.com/likes",
            "https://api-v2.soundcloud.com:8443/likes",
            "http://api-v2.soundcloud.com/likes",
        )) {
            assertNull(SoundCloudClient.nextHref(page.put("next_href", bad)))
        }
    }

    @Test fun discoverFlattensNestedCollectionsAndSkipsPlaylists() {
        val root = JSONObject("""
            {"collection": [
                {"track": {"id": 11, "title": "First", "kind": "track", "duration": 1200, "user": {"username": "A"}}},
                {"playlist": {"tracks": [{"id": 12, "title": "Second", "duration": 1600, "user": {"username": "B"}}]}},
                {"kind": "playlist", "id": 13, "title": "Not a track"}
            ]}
        """)
        assertEquals(listOf("11", "12"), SoundCloudClient.discoverTracks(root).map { it.id })
    }

    @Test fun soundCloudUrlDetectionOnlyAcceptsSoundCloudHosts() {
        assertTrue(SoundCloudClient.isSoundCloudUrl("https://soundcloud.com/artist/track"))
        assertTrue(SoundCloudClient.isSoundCloudUrl("http://soundcloud.com/artist/track"))
        assertTrue(SoundCloudClient.isSoundCloudUrl("https://m.soundcloud.com/artist/track"))
        assertFalse(SoundCloudClient.isSoundCloudUrl("https://soundcloud.com.evil.test/artist/track"))
        assertFalse(SoundCloudClient.isSoundCloudUrl("https://soundcloud.com@evil.test/artist"))
        assertFalse(SoundCloudClient.isSoundCloudUrl("https://example.com/artist/track"))
        assertFalse(SoundCloudClient.isSoundCloudUrl("Midnight Drive"))
    }

    @Test fun parseResolvedHandlesTrackPlaylistAndErrors() {
        val client = SoundCloudClient(token = { null })
        val track = client.parseResolved(JSONObject("""
            {"kind": "track", "id": 77, "title": "Resolved", "duration": 1200,
             "user": {"username": "A"}}
        """))
        assertEquals(listOf("77"), track.map { it.id })

        val playlist = client.parseResolved(JSONObject("""
            {"kind": "playlist", "id": 9, "title": "Mix", "tracks": [
                {"id": 1, "title": "One", "duration": 1000, "user": {"username": "A"}},
                {"id": 2, "title": "Two", "duration": 2000, "user": {"username": "B"}}
            ]}
        """))
        assertEquals(listOf("1", "2"), playlist.map { it.id })

        var failed = false
        try {
            client.parseResolved(JSONObject("""{"kind": "user", "id": 5}"""))
        } catch (_: com.musiccli.android.sources.SourceException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test fun discoverDeduplicatesTracksKeepingOrder() {
        val root = JSONObject("""
            {"collection": [
                {"track": {"id": 11, "title": "First", "kind": "track", "duration": 1200, "user": {"username": "A"}}},
                {"track": {"id": 12, "title": "Second", "kind": "track", "duration": 1600, "user": {"username": "B"}}},
                {"track": {"id": 11, "title": "First again", "kind": "track", "duration": 1200, "user": {"username": "A"}}}
            ]}
        """)
        assertEquals(listOf("11", "12"), SoundCloudClient.discoverTracks(root).map { it.id })
    }
}
