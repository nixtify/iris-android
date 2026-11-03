package org.stypox.dicio.iris.music

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.json.JSONObject

class MusicProtocolTest : StringSpec({
    "provider request contains a fingerprint and genuine request fields without invented location or device" {
        val raw=ShazamProtocol.request("data:audio/vnd.shazam.sig;base64,AAAA",8000,1234567890000,"Europe/Berlin")
        val o=JSONObject(raw)
        o.has("geolocation") shouldBe false
        o.has("device") shouldBe false
        o.getJSONObject("signature").getLong("samplems") shouldBe 8000
        o.getLong("timestamp") shouldBe 1234567890000
    }
    "an empty match list is a genuine no-match; malformed responses are errors" {
        ShazamProtocol.parse("""{"matches":[]}""") shouldBe MusicResult.NoMatch
        ShazamProtocol.parse("{}") shouldBe MusicResult.Failed(MusicFailure.RESPONSE)
        ShazamProtocol.parse("not json") shouldBe MusicResult.Failed(MusicFailure.RESPONSE)
    }
    "real metadata is preserved while executable cover links are rejected" {
        val r=ShazamProtocol.parse("""{"track":{"title":"Song","subtitle":"Artist","images":{"coverart":"javascript:bad"},"url":"https://www.shazam.com/song/1"}}""") as MusicResult.Found
        r.track.title shouldBe "Song";r.track.artist shouldBe "Artist";r.track.cover shouldBe null
    }
    "null or numeric metadata never becomes an invented song title" {
        ShazamProtocol.parse("""{"track":{"title":null},"matches":[]}""") shouldBe MusicResult.NoMatch
        ShazamProtocol.parse("""{"track":{"title":42}}""") shouldBe MusicResult.Failed(MusicFailure.RESPONSE)
        val result=ShazamProtocol.parse("""{"track":{"title":"Real title","subtitle":null}}""") as MusicResult.Found
        result.track.artist shouldBe null
    }
    "platform links encode title and artist rather than execute provider text" {
        val song=RecognizedTrack("A & B?#","Artist",null,null)
        MusicDestination.entries.forEach { java.net.URI(it.searchUrl(song)).scheme shouldBe "https" }
    }
    "ambient recognition and current media metadata are distinct commands" {
        MusicCommands.matches("Welches Lied ist das?","de") shouldBe true
        MusicCommands.matches("what song is this?","en") shouldBe true
        MusicCommands.matches("welches Lied läuft","de") shouldBe false
    }
})
