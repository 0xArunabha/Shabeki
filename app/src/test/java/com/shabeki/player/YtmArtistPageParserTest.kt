package com.shabeki.player

import com.shabeki.player.data.source.YouTubeMusicProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtmArtistPageParserTest {

    @Test
    fun parseArtistPageExtractsImmersiveHeaderBioAlbumsSinglesAndRelatedArtists() {
        val root = JSONObject(
            """
            {
              "header": {
                "musicImmersiveHeaderRenderer": {
                  "title": { "runs": [ { "text": "Miles Davis" } ] },
                  "description": { "runs": [ { "text": "Pioneering jazz trumpeter and composer." } ] },
                  "monthlyListenerCount": { "runs": [ { "text": "2.4M monthly audience" } ] },
                  "thumbnail": {
                    "musicThumbnailRenderer": {
                      "thumbnail": {
                        "thumbnails": [
                          { "url": "thumb/portrait=w226-h226" },
                          { "url": "thumb/portrait=w544-h544" }
                        ]
                      }
                    }
                  }
                }
              },
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "title": { "runs": [ { "text": "Songs" } ] },
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "vid_so_what" },
                                        "thumbnail": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "thumb/sowhat=w120-h120" }
                                              ]
                                            }
                                          }
                                        },
                                        "flexColumns": [
                                          {
                                            "musicResponsiveListItemFlexColumnRenderer": {
                                              "text": { "runs": [ { "text": "So What" } ] }
                                            }
                                          },
                                          {
                                            "musicResponsiveListItemFlexColumnRenderer": {
                                              "text": {
                                                "runs": [
                                                  {
                                                    "text": "Miles Davis",
                                                    "navigationEndpoint": {
                                                      "browseEndpoint": { "browseId": "UC_MILES" }
                                                    }
                                                  },
                                                  { "text": " • " },
                                                  { "text": "Kind of Blue" },
                                                  { "text": " • " },
                                                  { "text": "9:22" }
                                                ]
                                              }
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  ]
                                }
                              },
                              {
                                "musicCarouselShelfRenderer": {
                                  "header": {
                                    "musicCarouselShelfBasicHeaderRenderer": {
                                      "title": { "runs": [ { "text": "Albums" } ] }
                                    }
                                  },
                                  "contents": [
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Kind of Blue" } ] },
                                        "subtitle": { "runs": [ { "text": "Album • 1959" } ] },
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "MPREb_kob" }
                                        },
                                        "thumbnailRenderer": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "thumb/kob=w226-h226" }
                                              ]
                                            }
                                          }
                                        }
                                      }
                                    }
                                  ]
                                }
                              },
                              {
                                "musicCarouselShelfRenderer": {
                                  "header": {
                                    "musicCarouselShelfBasicHeaderRenderer": {
                                      "title": { "runs": [ { "text": "Singles & EPs" } ] }
                                    }
                                  },
                                  "contents": [
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Blue in Green" } ] },
                                        "subtitle": { "runs": [ { "text": "Single • 1960" } ] },
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "MPREb_single1" }
                                        },
                                        "thumbnailRenderer": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "thumb/s1=w226-h226" }
                                              ]
                                            }
                                          }
                                        }
                                      }
                                    }
                                  ]
                                }
                              },
                              {
                                "musicCarouselShelfRenderer": {
                                  "header": {
                                    "musicCarouselShelfBasicHeaderRenderer": {
                                      "title": { "runs": [ { "text": "Fans might also like" } ] }
                                    }
                                  },
                                  "contents": [
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Miles Davis" } ] },
                                        "subtitle": { "runs": [ { "text": "2.4M monthly audience" } ] },
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "UC_MILES" }
                                        }
                                      }
                                    },
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Not An Artist Album" } ] },
                                        "subtitle": { "runs": [ { "text": "Album" } ] },
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "MPREb_skip" }
                                        }
                                      }
                                    },
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "John Coltrane" } ] },
                                        "subtitle": { "runs": [ { "text": "1.1M subscribers" } ] },
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "UC_COLTRANE" }
                                        },
                                        "thumbnailRenderer": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [
                                                { "url": "thumb/coltrane=w226-h226" }
                                              ]
                                            }
                                          }
                                        }
                                      }
                                    },
                                    {
                                      "musicTwoRowItemRenderer": {
                                        "title": { "runs": [ { "text": "Bill Evans" } ] },
                                        "subtitle": { "runs": [ { "text": "640K subscribers" } ] },
                                        "navigationEndpoint": {
                                          "browseEndpoint": { "browseId": "UC_EVANS" }
                                        }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val page = YouTubeMusicProvider.parseArtistPage(
            root = root,
            artistNameFallback = "Fallback Name",
            artistBrowseId = "UC_MILES",
            limit = 20
        )

        assertEquals("Miles Davis", page.artistName)
        assertEquals("UC_MILES", page.artistBrowseId)
        assertEquals("thumb/portrait=w1200-h1200", page.artworkUri)
        assertEquals("Pioneering jazz trumpeter and composer.", page.description)
        assertEquals("2.4M monthly audience", page.subscriberText)

        assertEquals(1, page.topSongs.size)
        assertEquals("So What", page.topSongs.first().title)
        assertEquals("ytm_vid_so_what", page.topSongs.first().id)

        assertEquals(1, page.albums.size)
        assertEquals("MPREb_kob", page.albums.first().browseId)
        assertEquals("Kind of Blue", page.albums.first().title)
        assertEquals("1959", page.albums.first().yearLabel)
        assertFalse(page.albums.first().isSingle)

        assertEquals(1, page.singles.size)
        assertEquals("MPREb_single1", page.singles.first().browseId)
        assertEquals("Blue in Green", page.singles.first().title)
        assertEquals("1960", page.singles.first().yearLabel)
        assertTrue(page.singles.first().isSingle)

        assertEquals(listOf("UC_COLTRANE", "UC_EVANS"), page.relatedArtists.map { it.browseId })
        assertEquals("John Coltrane", page.relatedArtists.first().name)
        assertEquals("1.1M subscribers", page.relatedArtists.first().subscriberText)
        assertEquals("thumb/coltrane=w1200-h1200", page.relatedArtists.first().artworkUri)
    }

    @Test
    fun parseArtistPageFallsBackToVisualHeaderAndDescriptionShelf() {
        val root = JSONObject(
            """
            {
              "header": {
                "musicVisualHeaderRenderer": {
                  "title": { "runs": [ { "text": "Bill Evans" } ] },
                  "foregroundThumbnail": {
                    "musicThumbnailRenderer": {
                      "thumbnail": {
                        "thumbnails": [
                          { "url": "thumb/evans=s300" }
                        ]
                      }
                    }
                  },
                  "subscriptionButton": {
                    "subscribeButtonRenderer": {
                      "longSubscriberCountText": { "runs": [ { "text": "640K subscribers" } ] }
                    }
                  }
                }
              },
              "contents": {
                "musicDescriptionShelfRenderer": {
                  "description": { "runs": [ { "text": "Influential jazz pianist known for impressionist harmony." } ] }
                }
              }
            }
            """.trimIndent()
        )

        val page = YouTubeMusicProvider.parseArtistPage(
            root = root,
            artistNameFallback = "Bill Evans",
            artistBrowseId = "UC_EVANS",
            limit = 10
        )

        assertEquals("Bill Evans", page.artistName)
        assertEquals("thumb/evans=s1200", page.artworkUri)
        assertEquals("640K subscribers", page.subscriberText)
        assertEquals("Influential jazz pianist known for impressionist harmony.", page.description)
    }
}
