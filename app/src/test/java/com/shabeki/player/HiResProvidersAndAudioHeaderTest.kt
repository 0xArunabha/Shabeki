package com.shabeki.player

import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.db.SavedHiResTrackEntity
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.LocalMediaProvider
import com.shabeki.player.data.source.LosslessRadioProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HiResProvidersAndAudioHeaderTest {

    @Test
    fun parseArchiveSearchDocsHandlesArrayAndStringCreators() {
        val json = JSONObject(
            """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "kissa_concert_24bit",
                    "title": "Live at Studio Hall",
                    "creator": ["Quartet Ensemble", "Guest Soloist"],
                    "year": "2023"
                  },
                  {
                    "identifier": "solo_recital_16bit",
                    "title": "Evening Sonata",
                    "creator": "Solo Pianist",
                    "date": "2021-11-04T00:00:00Z"
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val docs = ArchiveOrgProvider.parseSearchDocs(json)
        assertEquals(2, docs.size)
        assertEquals("kissa_concert_24bit", docs[0].identifier)
        assertEquals("Quartet Ensemble", docs[0].creator)
        assertEquals("2023", docs[0].yearLabel)
        assertEquals("Solo Pianist", docs[1].creator)
        assertEquals("2021", docs[1].yearLabel)
    }

    @Test
    fun parseArchiveMetadataPrioritizes24BitFlacAndEncodesHttpsUrls() {
        val doc = ArchiveOrgProvider.ArchiveSearchDoc(
            identifier = "test_hi_res_2024",
            title = "Studio Master",
            creator = "Session Trio",
            yearLabel = "2024"
        )
        val root = JSONObject(
            """
            {
              "server": "ia800100.us.archive.org",
              "dir": "/12/items/test_hi_res_2024",
              "metadata": {
                "title": "Studio Master 24/96",
                "creator": "Session Trio"
              },
              "files": [
                {
                  "name": "01_Opening.flac",
                  "format": "Flac",
                  "length": "210.5",
                  "title": "Opening (16-bit)"
                },
                {
                  "name": "24bit/01 Opening Cut.flac",
                  "format": "24bit Flac",
                  "length": "03:45",
                  "track": "1",
                  "title": "Opening Cut"
                },
                {
                  "name": "24bit/02 sample preview.flac",
                  "format": "24bit Flac",
                  "length": "00:30",
                  "title": "Sample Preview"
                }
              ]
            }
            """.trimIndent()
        )

        val tracks = ArchiveOrgProvider.parseArchiveMetadataJson(doc, root)
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertEquals(SourceType.ARCHIVE_ORG, track.sourceType)
        assertEquals("Opening Cut", track.title)
        assertEquals("24-BIT FLAC", track.codecLabel)
        assertEquals(
            "https://ia800100.us.archive.org/12/items/test_hi_res_2024/24bit/01%20Opening%20Cut.flac",
            track.mediaUri
        )
        assertEquals(225_000L, track.durationMs)
    }

    @Test
    fun parseRadioParadiseBlockAndResolveCueByElapsedPosition() {
        val root = JSONObject(
            """
            {
              "url": "https://stream.radioparadise.com/blocks/chan/0/4/100-105.flac",
              "length": 1520.5,
              "end_event": 105,
              "song": {
                "1": {
                  "title": "Second Song",
                  "artist": "Artist B",
                  "album": "Album B",
                  "year": "2019",
                  "cover": "covers/l/12345.jpg",
                  "elapsed": 240000,
                  "duration": 210000
                },
                "0": {
                  "title": "First Song",
                  "artist": "Artist A",
                  "album": "Album A",
                  "year": "1998",
                  "cover": "https://img.radioparadise.com/covers/l/999.jpg",
                  "elapsed": 0,
                  "duration": 240000
                }
              }
            }
            """.trimIndent()
        )

        val block = LosslessRadioProvider.parseRadioParadiseBlock(root, "0")
        assertNotNull(block)
        block!!
        assertEquals("https://stream.radioparadise.com/blocks/chan/0/4/100-105.flac", block.streamUrl)
        assertEquals(1_520_500L, block.lengthMs)
        assertEquals(2, block.cues.size)

        val atStart = LosslessRadioProvider.cueForPosition(block.cues, 15_000L)
        assertEquals("First Song", atStart?.title)
        assertEquals("https://img.radioparadise.com/covers/l/999.jpg", atStart?.artworkUri)

        val later = LosslessRadioProvider.cueForPosition(block.cues, 300_000L)
        assertEquals("Second Song", later?.title)
        assertEquals("https://img.radioparadise.com/covers/l/12345.jpg", later?.artworkUri)
    }

    @Test
    fun parseLosslessHeaderExtractsFlacAndWavBitDepthAndSampleRate() {
        // 24-bit / 96000 Hz stereo FLAC header
        val flac96k24 = buildFlacHeader(sampleRateHz = 96_000, channels = 2, bitsPerSample = 24)
        val parsedFlac24 = LocalMediaProvider.parseLosslessHeader(flac96k24)
        assertNotNull(parsedFlac24)
        assertEquals("FLAC", parsedFlac24?.codecLabel)
        assertEquals(96_000, parsedFlac24?.sampleRateHz)
        assertEquals(24, parsedFlac24?.bitDepth)

        // 16-bit / 44100 Hz stereo FLAC header
        val flac44k16 = buildFlacHeader(sampleRateHz = 44_100, channels = 2, bitsPerSample = 16)
        val parsedFlac16 = LocalMediaProvider.parseLosslessHeader(flac44k16)
        assertEquals(44_100, parsedFlac16?.sampleRateHz)
        assertEquals(16, parsedFlac16?.bitDepth)

        // 24-bit / 192000 Hz WAV header with preceding JUNK chunk
        val wav192k24 = buildWavHeader(sampleRateHz = 192_000, channels = 2, bitsPerSample = 24)
        val parsedWav = LocalMediaProvider.parseLosslessHeader(wav192k24)
        assertNotNull(parsedWav)
        assertEquals("WAV", parsedWav?.codecLabel)
        assertEquals(192_000, parsedWav?.sampleRateHz)
        assertEquals(24, parsedWav?.bitDepth)

        // Invalid / short bytes return null
        assertNull(LocalMediaProvider.parseLosslessHeader(ByteArray(12)))
    }

    @Test
    fun backupCodecRoundTripsSavedHiResTracks() {
        val original = ShabekiBackupPayload(
            playlists = emptyList(),
            playlistTracks = emptyList(),
            favorites = emptyList(),
            savedYtmTracks = emptyList(),
            listeningLogs = emptyList(),
            savedHiResTracks = listOf(
                SavedHiResTrackEntity(
                    id = "ia_demo_1",
                    title = "Concert Etude",
                    artist = "Studio Pianist",
                    album = "Live 24-Bit",
                    catalogNumber = "IA-DEMO",
                    sideCode = "H1",
                    durationMs = 312_000L,
                    mediaUri = "https://archive.org/download/demo/01.flac",
                    artworkUri = "https://archive.org/services/img/demo",
                    codecLabel = "24-BIT FLAC",
                    yearLabel = "2024",
                    linerNote = "24-bit master",
                    addedAtMs = 5_000L
                )
            )
        )
        val encoded = ShabekiBackupCodec.encode(original, nowMs = 8_000L)
        assertTrue(encoded.contains("Concert Etude"))
        val decoded = ShabekiBackupCodec.decode(encoded)
        assertEquals(1, decoded.savedHiResTracks.size)
        assertEquals("24-BIT FLAC", decoded.savedHiResTracks.first().codecLabel)
        assertEquals("https://archive.org/download/demo/01.flac", decoded.savedHiResTracks.first().mediaUri)
    }

    private fun buildFlacHeader(sampleRateHz: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val bytes = ByteArray(42)
        bytes[0] = 'f'.code.toByte()
        bytes[1] = 'L'.code.toByte()
        bytes[2] = 'a'.code.toByte()
        bytes[3] = 'C'.code.toByte()
        bytes[4] = 0x80.toByte() // last metadata block, type 0 (STREAMINFO)
        bytes[5] = 0
        bytes[6] = 0
        bytes[7] = 34 // length 34

        val base = 8
        val chMinus1 = channels - 1
        val bpsMinus1 = bitsPerSample - 1
        bytes[base + 10] = ((sampleRateHz ushr 12) and 0xFF).toByte()
        bytes[base + 11] = ((sampleRateHz ushr 4) and 0xFF).toByte()
        bytes[base + 12] = (
            ((sampleRateHz and 0x0F) shl 4) or
                ((chMinus1 and 0x07) shl 1) or
                ((bpsMinus1 ushr 4) and 0x01)
            ).toByte()
        bytes[base + 13] = ((bpsMinus1 and 0x0F) shl 4).toByte()
        return bytes
    }

    private fun buildWavHeader(sampleRateHz: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val bytes = ByteArray(56)
        // RIFF .... WAVE
        bytes[0] = 'R'.code.toByte()
        bytes[1] = 'I'.code.toByte()
        bytes[2] = 'F'.code.toByte()
        bytes[3] = 'F'.code.toByte()
        bytes[8] = 'W'.code.toByte()
        bytes[9] = 'A'.code.toByte()
        bytes[10] = 'V'.code.toByte()
        bytes[11] = 'E'.code.toByte()

        // JUNK chunk (size = 4 -> skips 12..23)
        bytes[12] = 'J'.code.toByte()
        bytes[13] = 'U'.code.toByte()
        bytes[14] = 'N'.code.toByte()
        bytes[15] = 'K'.code.toByte()
        bytes[16] = 4

        // "fmt " chunk at offset 24 (size 16)
        val fmt = 24
        bytes[fmt] = 'f'.code.toByte()
        bytes[fmt + 1] = 'm'.code.toByte()
        bytes[fmt + 2] = 't'.code.toByte()
        bytes[fmt + 3] = ' '.code.toByte()
        bytes[fmt + 4] = 16 // chunkSize

        val data = fmt + 8
        bytes[data] = 1 // PCM
        bytes[data + 2] = channels.toByte()
        bytes[data + 4] = (sampleRateHz and 0xFF).toByte()
        bytes[data + 5] = ((sampleRateHz ushr 8) and 0xFF).toByte()
        bytes[data + 6] = ((sampleRateHz ushr 16) and 0xFF).toByte()
        bytes[data + 7] = ((sampleRateHz ushr 24) and 0xFF).toByte()
        bytes[data + 14] = (bitsPerSample and 0xFF).toByte()
        bytes[data + 15] = ((bitsPerSample ushr 8) and 0xFF).toByte()
        return bytes
    }
}
