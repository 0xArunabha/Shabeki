package com.shabeki.player.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.ui.reader.SpeechSentence
import com.shabeki.player.ui.reader.findSentenceIndexForPosition
import com.shabeki.player.ui.reader.isBengaliBook
import com.shabeki.player.ui.reader.splitChapterIntoSpeechSentences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReadAloudState(
    val isActive: Boolean = false,
    val isSpeaking: Boolean = false,
    val bookId: String? = null,
    val bookTitle: String = "",
    val currentChapterTitle: String = "",
    val currentSentence: SpeechSentence? = null,
    val speed: Float = 1.0f,
    val isBengaliBook: Boolean = false,
    val missingBengaliVoice: Boolean = false,
    val statusMessage: String? = null
)

class ReadAloudEngine(
    private val context: Context,
    private val repository: ShabekiRepository,
    private val shabekiController: ShabekiController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(ReadAloudState())
    val state: StateFlow<ReadAloudState> = _state.asStateFlow()

    var onPositionUpdated: ((String, ReadingPosition) -> Unit)? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeBook: BookItem? = null
    private var activeChapters: List<BookChapter> = emptyList()
    private var sentences: List<SpeechSentence> = emptyList()
    private var currentSentenceIndex = 0
    private var generation = 0
    private var totalBookWords = 0
    private var speakStartedAtMs = 0L

    private val afChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
            AudioManager.AUDIOFOCUS_GAIN -> { /* Wait for explicit user resume */ }
        }
    }

    private var focusRequest: AudioFocusRequest? = null

    init {
        scope.launch {
            val savedSpeed = repository.readAloudSpeedFlow.first()
            _state.update { it.copy(speed = savedSpeed) }
        }
    }

    fun startFrom(book: BookItem, chapters: List<BookChapter>, startPosition: ReadingPosition) {
        if (chapters.isEmpty()) return
        if (shabekiController.snapshot.value.isPlaying) {
            shabekiController.pause()
        }

        val bengali = isBengaliBook(book.title, book.language, chapters)
        generation++
        activeBook = book
        activeChapters = chapters

        _state.update {
            it.copy(
                isActive = true,
                isSpeaking = false,
                bookId = book.id,
                bookTitle = book.title,
                currentChapterTitle = chapters.getOrNull(startPosition.chapter)?.title.orEmpty(),
                isBengaliBook = bengali,
                missingBengaliVoice = false,
                statusMessage = "Preparing voice…"
            )
        }

        val prepareToken = generation
        scope.launch {
            val (built, wordCount) = withContext(Dispatchers.Default) {
                val sents = chapters.flatMap(::splitChapterIntoSpeechSentences)
                val words = sents.sumOf { countWordsFast(it.text) }
                sents to words
            }
            if (prepareToken != generation) return@launch
            if (built.isEmpty()) {
                _state.update {
                    it.copy(
                        isActive = false,
                        isSpeaking = false,
                        statusMessage = "No readable text found in this book."
                    )
                }
                return@launch
            }
            sentences = built
            totalBookWords = wordCount
            currentSentenceIndex = findSentenceIndexForPosition(
                sentences = built,
                chapterIndex = startPosition.chapter,
                itemIndex = startPosition.item,
                charOffset = startPosition.charOffset
            )
            initAndSpeak(bengali)
        }
    }

    private fun initAndSpeak(bengali: Boolean) {
        val existing = tts
        if (existing != null && ttsReady) {
            beginSpeakingPrepared(existing, bengali)
            return
        }
        runCatching { existing?.shutdown() }
        ttsReady = false
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (!_state.value.isActive) return@post
                if (status != TextToSpeech.SUCCESS) {
                    _state.update {
                        it.copy(
                            isSpeaking = false,
                            statusMessage = "Text-to-speech is not available on this phone."
                        )
                    }
                    return@post
                }
                val engine = tts ?: return@post
                ttsReady = true
                attachProgressListener(engine)
                beginSpeakingPrepared(engine, bengali)
            }
        }
    }

    private fun beginSpeakingPrepared(engine: TextToSpeech, bengali: Boolean) {
        if (bengali) {
            val selectedBn = findInstalledBengaliLocale(engine)
            if (selectedBn == null) {
                _state.update {
                    it.copy(
                        isSpeaking = false,
                        missingBengaliVoice = true,
                        statusMessage = "No Bengali voice is installed on your phone. Install Bengali speech data in Text-to-speech settings to read this book aloud."
                    )
                }
                syncForegroundService(stop = true)
                return
            }
            engine.language = selectedBn
        } else {
            val defaultLoc = Locale.getDefault()
            val chosen = if (defaultLoc.language.equals("en", true) &&
                engine.isLanguageAvailable(defaultLoc) >= TextToSpeech.LANG_AVAILABLE
            ) {
                defaultLoc
            } else {
                Locale.US
            }
            engine.language = chosen
        }

        if (shabekiController.snapshot.value.isPlaying) {
            shabekiController.pause()
        }
        requestSpeechAudioFocus()
        _state.update { it.copy(missingBengaliVoice = false, statusMessage = null) }
        speakCurrentSentence()
    }

    private fun findInstalledBengaliLocale(engine: TextToSpeech): Locale? {
        val candidates = listOf(
            Locale.forLanguageTag("bn-BD"),
            Locale.forLanguageTag("bn-IN"),
            Locale.forLanguageTag("bn")
        )
        for (loc in candidates) {
            val avail = runCatching { engine.isLanguageAvailable(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                val hasOfflineOrAnyVoice = runCatching {
                    val voices = engine.voices
                    voices == null || voices.isEmpty() || voices.any { v -> v.locale.language.equals("bn", true) }
                }.getOrDefault(true)
                if (hasOfflineOrAnyVoice) return loc
            }
        }
        return null
    }

    private fun attachProgressListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val idx = parseUtteranceIndex(utteranceId) ?: return
                mainHandler.post {
                    if (idx !in sentences.indices) return@post
                    val s = sentences[idx]
                    val chTitle = activeChapters.getOrNull(s.chapterIndex)?.title.orEmpty()
                    _state.update {
                        it.copy(
                            isSpeaking = true,
                            currentSentence = s,
                            currentChapterTitle = chTitle,
                            statusMessage = null
                        )
                    }
                    syncForegroundService(stop = false)
                    publishSentenceProgress(s)
                }
            }

            override fun onDone(utteranceId: String?) {
                val idx = parseUtteranceIndex(utteranceId) ?: return
                mainHandler.post {
                    onSentenceCompleted(idx)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    _state.update { it.copy(isSpeaking = false, statusMessage = "Speech engine interrupted.") }
                    syncForegroundService(stop = false)
                }
            }
        })
    }

    private fun parseUtteranceIndex(utteranceId: String?): Int? {
        val parts = utteranceId?.split(':') ?: return null
        if (parts.size != 2) return null
        if (parts[0].toIntOrNull() != generation) return null
        return parts[1].toIntOrNull()
    }

    private fun speakCurrentSentence() {
        val engine = tts ?: return
        if (!ttsReady) return
        val sentence = sentences.getOrNull(currentSentenceIndex) ?: run {
            finishBookReading()
            return
        }
        if (speakStartedAtMs == 0L) speakStartedAtMs = System.currentTimeMillis()
        generation++
        engine.setSpeechRate(_state.value.speed.coerceIn(0.75f, 2.0f))
        val chTitle = activeChapters.getOrNull(sentence.chapterIndex)?.title.orEmpty()
        _state.update {
            it.copy(
                isActive = true,
                isSpeaking = true,
                currentSentence = sentence,
                currentChapterTitle = chTitle,
                statusMessage = null
            )
        }
        syncForegroundService(stop = false)
        publishSentenceProgress(sentence)
        val uttId = "${generation}:${currentSentenceIndex}"
        engine.speak(sentence.text, TextToSpeech.QUEUE_FLUSH, null, uttId)
    }

    private fun onSentenceCompleted(completedIdx: Int) {
        if (!_state.value.isSpeaking) return
        val prevSentence = sentences.getOrNull(completedIdx)
        val nextIdx = completedIdx + 1
        if (nextIdx >= sentences.size) {
            finishBookReading()
            return
        }
        val nextSentence = sentences[nextIdx]
        if (prevSentence != null &&
            nextSentence.chapterIndex != prevSentence.chapterIndex &&
            shabekiController.sleepTimerOption.value == SleepTimerOption.END_OF_TRACK
        ) {
            currentSentenceIndex = nextIdx
            shabekiController.setSleepTimer(SleepTimerOption.OFF)
            pause()
            _state.update { it.copy(statusMessage = "Sleep timer paused at end of chapter") }
            return
        }
        currentSentenceIndex = nextIdx
        speakCurrentSentence()
    }

    private fun finishBookReading() {
        flushSpeakingMinutes()
        val book = activeBook
        if (book != null && activeChapters.isNotEmpty()) {
            scope.launch {
                repository.setBookFinished(book, finished = true)
            }
        }
        generation++
        runCatching { tts?.stop() }
        abandonSpeechAudioFocus()
        _state.update {
            it.copy(
                isSpeaking = false,
                currentSentence = sentences.lastOrNull(),
                statusMessage = "Finished reading aloud"
            )
        }
        syncForegroundService(stop = false)
    }

    fun togglePlayPause() {
        if (_state.value.isSpeaking) pause() else resume()
    }

    fun pause() {
        if (!_state.value.isActive) return
        flushSpeakingMinutes()
        generation++
        runCatching { tts?.stop() }
        abandonSpeechAudioFocus()
        _state.update { it.copy(isSpeaking = false) }
        syncForegroundService(stop = false)
    }

    fun resume() {
        val book = activeBook ?: return
        if (sentences.isEmpty() || _state.value.missingBengaliVoice) return
        if (shabekiController.snapshot.value.isPlaying) {
            shabekiController.pause()
        }
        _state.update { it.copy(isActive = true) }
        initAndSpeak(isBengaliBook(book.title, book.language, activeChapters))
    }

    fun nextSentence() {
        if (sentences.isEmpty()) return
        currentSentenceIndex = (currentSentenceIndex + 1).coerceAtMost(sentences.lastIndex)
        if (_state.value.isSpeaking) {
            speakCurrentSentence()
        } else {
            val s = sentences[currentSentenceIndex]
            val chTitle = activeChapters.getOrNull(s.chapterIndex)?.title.orEmpty()
            _state.update { it.copy(currentSentence = s, currentChapterTitle = chTitle) }
            publishSentenceProgress(s)
            syncForegroundService(stop = false)
        }
    }

    fun previousSentence() {
        if (sentences.isEmpty()) return
        currentSentenceIndex = (currentSentenceIndex - 1).coerceAtLeast(0)
        if (_state.value.isSpeaking) {
            speakCurrentSentence()
        } else {
            val s = sentences[currentSentenceIndex]
            val chTitle = activeChapters.getOrNull(s.chapterIndex)?.title.orEmpty()
            _state.update { it.copy(currentSentence = s, currentChapterTitle = chTitle) }
            publishSentenceProgress(s)
            syncForegroundService(stop = false)
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 2.0f)
        _state.update { it.copy(speed = clamped) }
        scope.launch { repository.setReadAloudSpeed(clamped) }
        if (_state.value.isSpeaking) {
            speakCurrentSentence()
        } else {
            runCatching { tts?.setSpeechRate(clamped) }
        }
    }

    fun stop() {
        flushSpeakingMinutes()
        generation++
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
        sentences = emptyList()
        activeChapters = emptyList()
        activeBook = null
        currentSentenceIndex = 0
        abandonSpeechAudioFocus()
        _state.update {
            ReadAloudState(speed = it.speed)
        }
        syncForegroundService(stop = true)
    }

    private fun publishSentenceProgress(sentence: SpeechSentence) {
        val book = activeBook ?: return
        val chapters = activeChapters
        if (chapters.isEmpty()) return
        val pos = ReadingPosition(sentence.chapterIndex, sentence.itemIndex, sentence.startChar)
        onPositionUpdated?.invoke(book.id, pos)

        val safeCh = sentence.chapterIndex.coerceIn(0, chapters.lastIndex)
        val paraCount = chapters[safeCh].bodyParagraphs.size
        val withinCh = (sentence.itemIndex.toFloat() / (paraCount + 1)).coerceIn(0f, 0.99f)
        val overall = ((safeCh.toFloat() + withinCh) / chapters.size.toFloat()).coerceIn(0.01f, 1f)
        scope.launch {
            repository.upsertBookProgress(
                BookProgress(
                    bookId = book.id,
                    chapterIndex = safeCh,
                    scrollOffset = sentence.itemIndex,
                    positionMs = 0L,
                    progressFraction = overall,
                    totalWords = totalBookWords,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            repository.setExactReaderPosition(book.id, pos)
        }
    }

    private fun flushSpeakingMinutes() {
        val start = speakStartedAtMs
        if (start <= 0L) return
        speakStartedAtMs = 0L
        val elapsedSec = ((System.currentTimeMillis() - start) / 1000L).coerceIn(0L, 14_400L)
        if (elapsedSec >= 5L) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            scope.launch { repository.recordDailyReading(today, deltaSeconds = elapsedSec) }
        }
    }

    private fun syncForegroundService(stop: Boolean) {
        val intent = Intent(context, ReadAloudService::class.java).apply {
            action = if (stop) ReadAloudService.ACTION_STOP_SERVICE else ReadAloudService.ACTION_UPDATE
        }
        if (stop) {
            runCatching { context.stopService(intent) }
        } else {
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }

    private fun requestSpeechAudioFocus() {
        val am = audioManager ?: return
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(afChangeListener, mainHandler)
            .build()
        val res = am.requestAudioFocus(req)
        focusRequest = if (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED || res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
            req
        } else {
            null
        }
    }

    private fun countWordsFast(text: String): Int {
        var words = 0
        var inWord = false
        for (i in text.indices) {
            val ws = text[i].isWhitespace()
            if (!ws && !inWord) {
                words++
                inWord = true
            } else if (ws) {
                inWord = false
            }
        }
        return words
    }

    private fun abandonSpeechAudioFocus() {
        val am = audioManager ?: return
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
        focusRequest = null
    }
}
