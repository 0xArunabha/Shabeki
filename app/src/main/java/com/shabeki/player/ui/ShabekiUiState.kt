package com.shabeki.player.ui

import androidx.compose.ui.graphics.Color
import com.shabeki.player.data.lyrics.AutoSyncStatus
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.AlbumDetailState
import com.shabeki.player.data.model.ArtistProfileState
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.AuthorProfileState
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.CacheSummary
import com.shabeki.player.data.model.CachedTrackInfo
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateSort
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.ImportBatchRecord
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.LibraryQuickHub
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.PlaylistMigrationUiState
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.model.SettingsSection
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.SkipSignal
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.source.AppUpdateUiState
import com.shabeki.player.data.source.DictionaryResult
import com.shabeki.player.data.source.CrashReportSummary
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.data.source.RecordSession

data class ShabekiUiState(
    val activeRoom: ShabekiRoom = ShabekiRoom.MUSIC,
    val currentTab: MainDestination = MainDestination.LOUNGE,
    val dostoyTab: DostoyDestination = DostoyDestination.DESK,
    val isPlatterExpanded: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val settingsSection: SettingsSection = SettingsSection.OVERVIEW,
    val deckMode: PlatterDeckMode = PlatterDeckMode.SLEEVE,
    val crates: List<AlbumCrate> = emptyList(),
    val allTracks: List<Track> = emptyList(),
    val localTrackCount: Int = 0,
    val ytmTrackCount: Int = 0,
    val hiResTrackCount: Int = 0,
    val selectedCrateId: String = "",
    val crateFilter: CrateFilter = CrateFilter.ALL,
    val crateViewMode: CrateViewMode = CrateViewMode.SONGS,
    val crateSort: CrateSort = CrateSort.FILED,
    val librarySearchQuery: String = "",
    val discoverQuery: String = "",
    val searchSourceTab: SearchCatalogSource = SearchCatalogSource.ALL,
    val ytmResults: List<Track> = emptyList(),
    val archiveOrgResults: List<Track> = emptyList(),
    val radioStations: List<Track> = emptyList(),
    val radioBrowserResults: List<Track> = emptyList(),
    val navidromeResults: List<Track> = emptyList(),
    val featuredHiResTracks: List<Track> = emptyList(),
    val isLoadingFeaturedHiRes: Boolean = false,
    val isSearchingYtm: Boolean = false,
    val isSearchingArchiveOrg: Boolean = false,
    val isSearchingRadio: Boolean = false,
    val isSearchingNavidrome: Boolean = false,
    val radioSearchError: String? = null,
    val navidromeError: String? = null,
    val navidromeStatusMessage: String? = null,
    val hasAudioPermission: Boolean = false,
    val lyrics: List<LyricLine> = emptyList(),
    val lyricsSynced: Boolean = false,
    val lyricsSourceLabel: String = "",
    val isLoadingLyrics: Boolean = false,
    val lyricOffsetMs: Long = 0L,
    val autoSyncStatus: AutoSyncStatus = AutoSyncStatus.Idle,
    val showLinerNotesSheet: Boolean = false,
    val linerNotesTab: Int = 0,
    val isLyricsStageOpen: Boolean = false,
    val lyricsMotionStyle: LyricsMotionStyle = LyricsMotionStyle.SMOOTH,
    val lyricsFocusMode: Boolean = false,
    val lyricsRomanizationEnabled: Boolean = true,
    val liveLyricsPillEnabled: Boolean = false,
    val floatingLyricsEnabled: Boolean = false,
    val albumSeedColor: Color? = null,
    val albumBackdropPalette: AlbumBackdropPalette? = null,
    val statusBanner: String? = null,
    val favoriteIds: Set<String> = emptySet(),
    val playlists: List<ShabekiPlaylist> = emptyList(),
    val cachedVideoIds: Set<String> = emptySet(),
    val downloadingVideoIds: Set<String> = emptySet(),
    val cachedTracks: List<CachedTrackInfo> = emptyList(),
    val playlistSyncProgress: Map<String, Pair<Int, Int>> = emptyMap(),
    val cacheSummary: CacheSummary = CacheSummary(),
    val streamCacheUsedBytes: Long = 0L,
    val streamCacheLimitMb: Int = com.shabeki.player.data.source.CacheLimitPolicy.DEFAULT_LIMIT_MB,
    val crossfadeSeconds: Int = 0,
    val playlistPickerTrack: Track? = null,
    // Sources configuration
    val opdsFeeds: List<OpdsFeedConfig> = OpdsBooksProvider.DEFAULT_PRESET_FEEDS,
    val navidromeConfig: NavidromeConfig = NavidromeConfig(),
    // Dostoy Reading Room (Audiobooks + E-Books)
    val modernEssentialBooks: List<BookItem> = emptyList(),
    val featuredAudiobooks: List<BookItem> = emptyList(),
    val featuredEbooks: List<BookItem> = emptyList(),
    val isLoadingFeaturedBooks: Boolean = false,
    val bookSearchQuery: String = "",
    val bookSearchFilter: DostoyCatalogFilter = DostoyCatalogFilter.ALL,
    val bookSearchLanguage: BookLanguageFilter = BookLanguageFilter.ALL,
    val bookSearchResults: List<BookItem> = emptyList(),
    val modernSearchResults: List<BookItem> = emptyList(),
    val isSearchingBooks: Boolean = false,
    val bookSearchHasMore: Boolean = false,
    val isLoadingMoreBooks: Boolean = false,
    val bookSearchErrors: List<String> = emptyList(),
    val selectedBookForDetail: BookItem? = null,
    val isLoadingBookForDetail: Boolean = false,
    val cachedBooksBytes: Long = 0L,
    // E-Book Reader Overlay
    val activeReadingBook: BookItem? = null,
    val activeReaderChapters: List<BookChapter> = emptyList(),
    val activeReaderTotalWords: Int = 0,
    val activeReaderChapterIndex: Int = 0,
    val activeReaderScrollOffset: Int = 0,
    val activeReaderCharOffset: Int = 0,
    val showCoverTitlePage: Boolean = false,
    val isLoadingBookContent: Boolean = false,
    val readerError: String? = null,
    // In-Reader Dictionary Lookup
    val dictionaryWord: String? = null,
    val dictionaryResult: DictionaryResult? = null,
    val isLoadingDictionary: Boolean = false,
    // Audiobook Fullscreen Deck
    val activeAudiobook: BookItem? = null,
    val isAudiobookDeckExpanded: Boolean = false,
    // Phase 4: Pairing, Vinyl Crackle, Scrobbling & Monthly Ledger
    val bookMusicPairings: Map<String, String> = emptyMap(),
    val vinylCrackleEnabled: Boolean = false,
    val vinylCrackleVolume: Float = 0.25f,
    val scrobbleConfig: ScrobbleConfig = ScrobbleConfig(),
    val scrobbleStatusMessage: String? = null,
    val pendingScrobbleCount: Int = 0,
    val selectedLedgerMonth: String = MonthlyLedgerEngine.currentYearMonth(),
    /** The songs last started from the monthly summary, until anything else is played. */
    val recordSession: RecordSession? = null,
    // Phase 5: Ready for friends
    val wifiOnlyDownloads: Boolean = true,
    val crashReportSummary: CrashReportSummary? = null,
    val hasLoadedOnboardingState: Boolean = false,
    val showWelcomeOnboarding: Boolean = false,
    val isStartupStateReady: Boolean = false,
    // Discovery, Taste Picker & Hot Shelves
    val tastePreferences: TastePreferences = TastePreferences(),
    val hotCatalog: HotCatalogState = HotCatalogState(),
    val showTasteEditorSheet: Boolean = false,
    val hotSeeAllShelfKey: String? = null,
    val selectedTopChartPlaylistId: String? = null,
    val resolvingHotTrackId: String? = null,
    val activeSearchScope: SearchScope = SearchScope.MUSIC,
    val recentMusicSearches: List<String> = emptyList(),
    val recentBookSearches: List<String> = emptyList(),
    val autoplayEnabled: Boolean = true,
    val notRecommendedIds: Set<String> = emptySet(),
    val skipSignals: List<SkipSignal> = emptyList(),
    val undoNotRecommendedTrackId: String? = null,
    val libraryLayoutMode: LibraryLayoutMode = LibraryLayoutMode.LIST,
    val libraryQuickHub: LibraryQuickHub = LibraryQuickHub.NONE,
    val importBatches: List<ImportBatchRecord> = emptyList(),
    val isManageImportsOpen: Boolean = false,
    val resyncingPlaylistId: String? = null,
    val playlistMigration: PlaylistMigrationUiState = PlaylistMigrationUiState(),
    val appUpdate: AppUpdateUiState = AppUpdateUiState(),
    val listenerProfile: ListenerProfile = ListenerProfile(),
    val audioGearProfiles: List<AudioGearProfile> = emptyList(),
    val isVoiceClarityAutoActive: Boolean = false,
    // Notes notebook, author profile, book shelves, album & artist pages
    val isNotesNotebookOpen: Boolean = false,
    val authorProfileState: AuthorProfileState? = null,
    val albumDetailState: AlbumDetailState? = null,
    val artistProfileState: ArtistProfileState? = null,
    val selectedBookShelfId: String? = null,
    val bookShelfPickerBook: BookItem? = null
)
