package com.shabeki.player.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.BookMergeEngine
import com.shabeki.player.data.source.LosslessRadioProvider
import com.shabeki.player.data.source.QueueManipulator
import com.shabeki.player.data.source.SideSplitEngine
import com.shabeki.player.widget.ShabekiWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShabekiController(
    private val context: Context,
    private val acousticsEngine: AcousticsEngine,
    private val radioProvider: LosslessRadioProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var tickerJob: Job? = null
    private var sleepJob: Job? = null
    private var fadeInJob: Job? = null
    private var flipJob: Job? = null
    private var lastAudiobookPausedAtMs: Long = 0L
    private var pendingResumePositionMs: Long = 0L
    private var stagedQueueNeedsApply: Boolean = false
    private var windowStartIndex: Int = 0
    private var sideBFirstTrackId: String? = null
    private var flipPauseDurationMs: Long = 2800L

    private var activeQueue: List<Track> = emptyList()
    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _sleepTimerOption = MutableStateFlow(SleepTimerOption.OFF)
    val sleepTimerOption: StateFlow<SleepTimerOption> = _sleepTimerOption.asStateFlow()

    private val _sleepRemainingSec = MutableStateFlow<Int?>(null)
    val sleepRemainingSec: StateFlow<Int?> = _sleepRemainingSec.asStateFlow()

    private val _crossfadeSeconds = MutableStateFlow(0)
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    private val _failedTracks = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Ids of songs the player has given up on. It then stands still until something is asked of it. */
    val failedTracks: SharedFlow<String> = _failedTracks.asSharedFlow()

    var onTrackStarted: ((Track) -> Unit)? = null
    var onSleepTimerExpired: (() -> Unit)? = null
    var onPlaybackResumed: (() -> Unit)? = null

    init {
        scope.launch {
            acousticsEngine.resolvedTrackSpecs.collect { spec ->
                updateCurrentTrackAudioSpec(
                    trackId = spec.trackId,
                    sampleRateHz = spec.sampleRateHz,
                    bitDepth = spec.bitDepth,
                    codecLabel = spec.codecLabel,
                    formatShort = spec.formatShort
                )
            }
        }
    }

    /** A play request made before the player was ready; run as soon as it connects. */
    private var pendingPlay: ((MediaController) -> Unit)? = null

    private val sessionListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            // Forget the dead controller so that the next request connects again.
            mediaController = null
            controllerFuture = null
            stopTicker()
            _snapshot.update { it.copy(isPlaying = false, isBuffering = false) }
        }
    }

    fun ensureConnected() {
        if (mediaController == null) {
            connect()
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, ShabekiPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken)
            .setListener(sessionListener)
            .buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }
                .onSuccess { controller ->
                    mediaController = controller
                    controller.addListener(playerListener)
                    val pending = pendingPlay
                    pendingPlay = null
                    if (pending != null) {
                        pending.invoke(controller)
                    } else if (!stagedQueueNeedsApply && controller.mediaItemCount > 0) {
                        syncFromPlayer(controller)
                    }
                }
                .onFailure {
                    // Allow another attempt, and say so if someone was waiting for sound.
                    controllerFuture = null
                    if (pendingPlay != null) {
                        pendingPlay = null
                        _snapshot.update {
                            it.copy(playbackError = "Couldn't start the player. Tap play to try again.")
                        }
                    }
                }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stageQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        forceStage: Boolean = false
    ) {
        if (tracks.isEmpty()) return
        if (!forceStage && _snapshot.value.currentTrack != null) return
        val clamped = startIndex.coerceIn(0, tracks.lastIndex)
        activeQueue = tracks
        sideBFirstTrackId = null
        val selected = tracks[clamped]
        val safePos = startPositionMs.coerceAtLeast(0L)
        pendingResumePositionMs = safePos
        stagedQueueNeedsApply = true
        _positionMs.value = safePos
        _snapshot.update {
            it.copy(
                currentTrack = selected,
                queue = tracks,
                positionMs = safePos,
                durationMs = selected.durationMs
            )
        }
        ShabekiWidgetProvider.updateTrackState(context, selected, false)
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        speedOverride: Float? = null
    ) {
        if (tracks.isEmpty()) return
        sideBFirstTrackId = null
        flipJob?.cancel()
        playQueueInternal(tracks, startIndex, startPositionMs, speedOverride)
    }

    fun playWithVinylSides(
        tracks: List<Track>,
        startSideB: Boolean = false,
        flipPauseMs: Long = 2800L
    ) {
        val split = SideSplitEngine.splitIntoSides(tracks)
        if (split == null) {
            playQueue(tracks, 0)
            return
        }
        flipJob?.cancel()
        sideBFirstTrackId = split.sideBTracks.firstOrNull()?.id
        flipPauseDurationMs = flipPauseMs.coerceIn(1200L, 6000L)
        val startIdx = if (startSideB) split.sideBStartIndex else 0
        playQueueInternal(split.allTracks, startIdx, 0L, null)
    }

    fun playNext(track: Track) {
        val curId = _snapshot.value.currentTrack?.id
        val curIdx = activeQueue.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        if (activeQueue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val res = QueueManipulator.playNext(activeQueue, curIdx, track)
        applyQueueMutation(res.queue, res.currentIndex)
    }

    fun addToQueue(track: Track) {
        val curId = _snapshot.value.currentTrack?.id
        val curIdx = activeQueue.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        if (activeQueue.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val res = QueueManipulator.addToQueue(activeQueue, curIdx, track)
        applyQueueMutation(res.queue, res.currentIndex)
    }

    /**
     * Appends [tracks] to the end of the active queue cleanly without interrupting playback.
     */
    fun appendTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (activeQueue.isEmpty()) {
            playQueue(tracks, 0)
            return
        }
        val existingIds = activeQueue.mapTo(HashSet()) { it.id }
        val fresh = tracks.filter { it.id !in existingIds }
        if (fresh.isEmpty()) return
        val newQueue = activeQueue + fresh
        activeQueue = newQueue
        _snapshot.update { it.copy(queue = newQueue) }
        if (stagedQueueNeedsApply) return
        val controller = mediaController ?: return
        val remainingSpace = (100 - controller.mediaItemCount).coerceAtLeast(0)
        if (remainingSpace > 0) {
            controller.addMediaItems(fresh.take(remainingSpace).map(::trackToMediaItem))
        }
    }

    /**
     * Removes any upcoming queue occurrences matching [trackIds] while keeping the active track intact.
     */
    fun removeTrackIdsFromUpcomingQueue(trackIds: Set<String>) {
        if (trackIds.isEmpty() || activeQueue.isEmpty()) return
        val curId = _snapshot.value.currentTrack?.id
        val curIdx = activeQueue.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        val filtered = activeQueue.filterIndexed { idx, t ->
            idx <= curIdx || (t.id !in trackIds && (t.ytmVideoId == null || "ytm_${t.ytmVideoId}" !in trackIds))
        }
        if (filtered.size != activeQueue.size) {
            applyQueueMutation(filtered, curIdx)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (activeQueue.isEmpty()) return
        val curId = _snapshot.value.currentTrack?.id
        val curIdx = activeQueue.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        val res = QueueManipulator.moveItem(activeQueue, curIdx, fromIndex, toIndex)
        applyQueueMutation(res.queue, res.currentIndex)
    }

    fun removeQueueItem(index: Int) {
        if (activeQueue.isEmpty()) return
        val curId = _snapshot.value.currentTrack?.id
        val curIdx = activeQueue.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        val res = QueueManipulator.removeAt(activeQueue, curIdx, index)
        if (res.queue.isEmpty()) {
            clearQueue()
        } else {
            applyQueueMutation(res.queue, res.currentIndex)
        }
    }

    fun clearQueue() {
        flipJob?.cancel()
        sideBFirstTrackId = null
        activeQueue = emptyList()
        stagedQueueNeedsApply = false
        windowStartIndex = 0
        pendingResumePositionMs = 0L
        _positionMs.value = 0L
        acousticsEngine.setAudiobookPlaybackActive(false)
        acousticsEngine.pollLiveTelemetry(false)
        mediaController?.apply {
            stop()
            clearMediaItems()
        }
        _snapshot.update {
            it.copy(
                currentTrack = null,
                queue = emptyList(),
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                flipPauseMessage = null
            )
        }
    }

    private fun applyQueueMutation(newQueue: List<Track>, newCurrentIdx: Int) {
        val prevCurId = _snapshot.value.currentTrack?.id
        activeQueue = newQueue
        val nextTrack = newQueue.getOrNull(newCurrentIdx)
        val controller = mediaController
        _snapshot.update {
            it.copy(
                queue = newQueue,
                currentTrack = nextTrack,
                durationMs = nextTrack?.durationMs ?: it.durationMs
            )
        }
        if (controller != null && !stagedQueueNeedsApply && controller.mediaItemCount > 0 && newQueue.isNotEmpty()) {
            if (windowStartIndex == 0 && newQueue.size <= 100 && nextTrack?.id == prevCurId) {
                val curPlayerIdx = controller.currentMediaItemIndex
                val pos = controller.currentPosition.coerceAtLeast(0L)
                val wasPlaying = controller.isPlaying
                val items = newQueue.map(::trackToMediaItem)
                if (curPlayerIdx in items.indices) {
                    // Replace only items before and after current index so audio never interrupts
                    val countBefore = curPlayerIdx
                    if (countBefore > 0) controller.removeMediaItems(0, countBefore)
                    val remainingAfter = controller.mediaItemCount - 1
                    if (remainingAfter > 0) controller.removeMediaItems(1, 1 + remainingAfter)
                    if (newCurrentIdx > 0) {
                        controller.addMediaItems(0, items.subList(0, newCurrentIdx))
                    }
                    if (newCurrentIdx < items.lastIndex) {
                        controller.addMediaItems(items.subList(newCurrentIdx + 1, items.size))
                    }
                    return
                } else {
                    controller.setMediaItems(items, newCurrentIdx.coerceIn(0, items.lastIndex), pos)
                    controller.prepare()
                    if (wasPlaying) controller.play()
                    return
                }
            } else if (nextTrack != null) {
                val pos = if (nextTrack.id == prevCurId) controller.currentPosition.coerceAtLeast(0L) else 0L
                val wasPlaying = controller.isPlaying
                val items = newQueue.take(100).map(::trackToMediaItem)
                windowStartIndex = 0
                controller.setMediaItems(items, newCurrentIdx.coerceIn(0, items.lastIndex), pos)
                controller.prepare()
                if (wasPlaying) controller.play()
            }
        }
    }

    private fun playQueueInternal(
        tracks: List<Track>,
        startIndex: Int,
        startPositionMs: Long,
        speedOverride: Float?
    ) {
        val clamped = startIndex.coerceIn(0, tracks.lastIndex)
        activeQueue = tracks
        val selected = tracks[clamped]
        pendingResumePositionMs = startPositionMs.coerceAtLeast(0L)

        _positionMs.value = startPositionMs.coerceAtLeast(0L)
        val isLikelyRemote = isLikelyRemoteStream(selected)
        _snapshot.update {
            it.copy(
                currentTrack = selected,
                queue = tracks,
                positionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = selected.durationMs,
                isBuffering = isLikelyRemote,
                flipPauseMessage = null
            )
        }

        val controller = mediaController
        if (controller == null) {
            pendingPlay = { ready ->
                applyQueueToPlayer(ready, tracks, clamped, startPositionMs, speedOverride)
            }
            connect()
            return
        }
        applyQueueToPlayer(controller, tracks, clamped, startPositionMs, speedOverride)
    }

    fun clearPlaybackError() {
        _snapshot.update { it.copy(playbackError = null) }
    }

    fun updateCurrentTrackCodec(codecLabel: String) {
        _snapshot.update { snap ->
            val curr = snap.currentTrack ?: return@update snap
            snap.copy(currentTrack = curr.copy(codecLabel = codecLabel))
        }
    }

    fun updateCurrentTrackAudioSpec(
        trackId: String? = null,
        sampleRateHz: Int? = null,
        bitDepth: Int? = null,
        codecLabel: String? = null,
        formatShort: String? = null
    ) {
        if (trackId != null) {
            activeQueue = activeQueue.map { t ->
                if (t.id == trackId) {
                    t.copy(
                        sampleRateHz = sampleRateHz ?: t.sampleRateHz,
                        bitDepth = bitDepth ?: t.bitDepth,
                        codecLabel = codecLabel?.takeIf { it.isNotBlank() } ?: t.codecLabel,
                        formatShort = formatShort?.takeIf { it.isNotBlank() } ?: t.formatShort
                    )
                } else t
            }
        }
        _snapshot.update { snap ->
            val curr = snap.currentTrack ?: return@update snap
            if (trackId != null && curr.id != trackId) {
                return@update snap.copy(queue = activeQueue)
            }
            val updated = curr.copy(
                sampleRateHz = sampleRateHz ?: curr.sampleRateHz,
                bitDepth = bitDepth ?: curr.bitDepth,
                codecLabel = codecLabel?.takeIf { it.isNotBlank() } ?: curr.codecLabel,
                formatShort = formatShort?.takeIf { it.isNotBlank() } ?: curr.formatShort
            )
            snap.copy(currentTrack = updated, queue = activeQueue)
        }
    }

    private fun applyQueueToPlayer(
        controller: MediaController,
        tracks: List<Track>,
        startIndex: Int,
        startPositionMs: Long = 0L,
        speedOverride: Float? = null
    ) {
        // Window MediaItem IPC list to avoid Binder TransactionTooLargeException on 1000+ track libraries
        val maxWindow = 100
        val winStart = if (tracks.size <= maxWindow) 0 else (startIndex - 35).coerceIn(0, tracks.size - maxWindow)
        val winEnd = (winStart + maxWindow).coerceAtMost(tracks.size)
        windowStartIndex = winStart
        val windowedTracks = tracks.subList(winStart, winEnd)
        val windowedStartIndex = (startIndex - winStart).coerceIn(0, windowedTracks.lastIndex)

        activeQueue = tracks
        stagedQueueNeedsApply = false
        lastAudiobookPausedAtMs = 0L
        fadeInJob?.cancel()
        controller.volume = 1f
        val items = windowedTracks.map(::trackToMediaItem)
        val startedTrack = windowedTracks.getOrNull(windowedStartIndex)
        _snapshot.update {
            it.copy(
                playbackError = null,
                queue = tracks,
                isBuffering = startedTrack?.let(::isLikelyRemoteStream) == true
            )
        }
        controller.setMediaItems(items, windowedStartIndex, startPositionMs.coerceAtLeast(0L))
        controller.prepare()
        controller.play()
        val ac = acousticsEngine.state.value
        val appliedSpeed = speedOverride ?: ac.speedMultiplier
        val appliedPitch = if (speedOverride != null) 1.0f else ac.pitchMultiplier
        controller.playbackParameters = PlaybackParameters(appliedSpeed, appliedPitch)
        acousticsEngine.setAudiobookPlaybackActive(startedTrack?.sourceType == SourceType.AUDIOBOOK)
        startedTrack?.let { onTrackStarted?.invoke(it) }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: run {
            if (activeQueue.isEmpty()) {
                connect()
            } else {
                val index = activeQueue.indexOfFirst { it.id == _snapshot.value.currentTrack?.id }
                playQueue(activeQueue, index.coerceAtLeast(0), _positionMs.value)
            }
            return
        }
        if ((stagedQueueNeedsApply || controller.mediaItemCount == 0) && activeQueue.isNotEmpty()) {
            val index = activeQueue.indexOfFirst { it.id == _snapshot.value.currentTrack?.id }.coerceAtLeast(0)
            playQueue(activeQueue, index, pendingResumePositionMs)
            return
        }
        if (controller.isPlaying || (controller.playWhenReady && controller.playbackState == Player.STATE_BUFFERING)) {
            controller.pause()
        } else {
            applySmartRewindIfNeeded(controller)
            controller.play()
        }
    }

    fun pause() {
        mediaController?.pause()
    }

    fun play() {
        val controller = mediaController
        if (controller == null || stagedQueueNeedsApply || controller.mediaItemCount == 0) {
            if (activeQueue.isNotEmpty()) {
                val index = activeQueue.indexOfFirst { it.id == _snapshot.value.currentTrack?.id }.coerceAtLeast(0)
                playQueue(activeQueue, index, pendingResumePositionMs)
            } else {
                connect()
            }
            return
        }
        applySmartRewindIfNeeded(controller)
        controller.play()
    }

    private fun applySmartRewindIfNeeded(controller: MediaController) {
        val curr = _snapshot.value.currentTrack ?: return
        val pausedAt = lastAudiobookPausedAtMs
        lastAudiobookPausedAtMs = 0L
        if (curr.sourceType != SourceType.AUDIOBOOK || pausedAt <= 0L) return
        val rewindMs = BookMergeEngine.computeSmartRewindMs(System.currentTimeMillis() - pausedAt)
        if (rewindMs > 0L) {
            val target = (controller.currentPosition - rewindMs).coerceAtLeast(0L)
            controller.seekTo(target)
            _positionMs.value = target
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController?.takeIf { !stagedQueueNeedsApply && it.mediaItemCount > 0 }
        if (controller == null) {
            if (activeQueue.isEmpty()) return
            val dur = _snapshot.value.durationMs
            val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
            pendingResumePositionMs = target
            _positionMs.value = target
            _snapshot.update { it.copy(positionMs = target) }
            return
        }
        val dur = controller.duration.takeIf { it > 0 } ?: _snapshot.value.durationMs
        val target = positionMs.coerceIn(0L, dur.coerceAtLeast(1L))
        controller.seekTo(target)
        _positionMs.value = target
    }

    fun seekRelativeMs(deltaMs: Long) {
        val controller = mediaController?.takeIf { !stagedQueueNeedsApply && it.mediaItemCount > 0 }
        if (controller == null) {
            if (activeQueue.isEmpty()) return
            val current = _positionMs.value.coerceAtLeast(0L)
            val dur = _snapshot.value.durationMs
            val maxPos = if (dur > 0L) dur else (current + kotlin.math.abs(deltaMs))
            val target = (current + deltaMs).coerceIn(0L, maxPos)
            pendingResumePositionMs = target
            _positionMs.value = target
            _snapshot.update { it.copy(positionMs = target) }
            return
        }
        val current = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0 } ?: _snapshot.value.durationMs
        val maxPos = if (dur > 0L) dur else (current + kotlin.math.abs(deltaMs))
        val target = (current + deltaMs).coerceIn(0L, maxPos)
        controller.seekTo(target)
        _positionMs.value = target
    }

    fun applyVoiceSpeed(speed: Float) {
        mediaController?.playbackParameters = PlaybackParameters(speed.coerceIn(0.8f, 2.2f), 1.0f)
    }

    fun skipNext() {
        val controller = mediaController?.takeIf { !stagedQueueNeedsApply && it.mediaItemCount > 0 }
        if (controller == null) {
            if (activeQueue.isEmpty()) return
            val curIdx = activeQueue.indexOfFirst { it.id == _snapshot.value.currentTrack?.id }.coerceAtLeast(0)
            if (curIdx + 1 < activeQueue.size) {
                stageQueue(activeQueue, curIdx + 1, 0L, forceStage = true)
            }
            return
        }
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        }
    }

    /** Goes on with the song after one that could not be played; false when that was the last. */
    fun skipFailedTrack(): Boolean {
        val controller = mediaController?.takeIf { it.hasNextMediaItem() } ?: return false
        controller.seekToNextMediaItem()
        controller.prepare()
        controller.play()
        return true
    }

    fun skipPrevious() {
        val controller = mediaController?.takeIf { !stagedQueueNeedsApply && it.mediaItemCount > 0 }
        if (controller == null) {
            if (activeQueue.isEmpty()) return
            val curIdx = activeQueue.indexOfFirst { it.id == _snapshot.value.currentTrack?.id }.coerceAtLeast(0)
            if (_positionMs.value > 3000L || curIdx <= 0) {
                pendingResumePositionMs = 0L
                _positionMs.value = 0L
                _snapshot.update { it.copy(positionMs = 0L) }
            } else {
                stageQueue(activeQueue, curIdx - 1, 0L, forceStage = true)
            }
            return
        }
        if (controller.currentPosition > 3000L || !controller.hasPreviousMediaItem()) {
            controller.seekTo(0L)
        } else {
            controller.seekToPreviousMediaItem()
        }
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        acousticsEngine.updateSpeedAndPitch(speed, pitch)
        val st = acousticsEngine.state.value
        mediaController?.playbackParameters = PlaybackParameters(st.speedMultiplier, st.pitchMultiplier)
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        val next = !controller.shuffleModeEnabled
        controller.shuffleModeEnabled = next
        _snapshot.update { it.copy(shuffleEnabled = next) }
    }

    fun toggleRepeatOne() {
        cycleRepeatMode()
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        val next = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = next
        _snapshot.update {
            it.copy(
                repeatOne = next == Player.REPEAT_MODE_ONE,
                repeatMode = next
            )
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 8)
        _crossfadeSeconds.value = clamped
        if (clamped == 0) {
            fadeInJob?.cancel()
            mediaController?.volume = 1f
        }
        if (mediaController?.isPlaying == true) {
            stopTicker()
            startTicker()
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepJob?.cancel()
        sleepJob = null
        _sleepTimerOption.value = option
        when (option) {
            SleepTimerOption.OFF -> _sleepRemainingSec.value = null
            SleepTimerOption.END_OF_TRACK -> _sleepRemainingSec.value = null
            else -> {
                val totalSec = (option.minutes ?: 15) * 60
                _sleepRemainingSec.value = totalSec
                sleepJob = scope.launch {
                    var remaining = totalSec
                    while (remaining > 0) {
                        delay(1000L)
                        remaining--
                        _sleepRemainingSec.value = remaining
                    }
                    // Gentle 1.5s fade-out before pausing at sleep deadline
                    mediaController?.let { controller ->
                        val startVol = controller.volume
                        for (step in 9 downTo 1) {
                            controller.volume = (startVol * (step / 10f)).coerceIn(0.05f, 1f)
                            delay(150L)
                        }
                        controller.pause()
                        controller.volume = 1f
                    }
                    onSleepTimerExpired?.invoke()
                    _sleepTimerOption.value = SleepTimerOption.OFF
                    _sleepRemainingSec.value = null
                }
            }
        }
    }

    private fun startFadeIn(controller: MediaController, durationMs: Long) {
        fadeInJob?.cancel()
        fadeInJob = scope.launch {
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(35L)
            for (i in 1..steps) {
                controller.volume = (0.15f + 0.85f * (i.toFloat() / steps)).coerceIn(0.15f, 1f)
                delay(stepDelay)
            }
            controller.volume = 1f
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                lastAudiobookPausedAtMs = 0L
                onPlaybackResumed?.invoke()
            } else {
                acousticsEngine.pollLiveTelemetry(false)
                if (_snapshot.value.currentTrack?.sourceType == SourceType.AUDIOBOOK) {
                    if (lastAudiobookPausedAtMs == 0L) {
                        lastAudiobookPausedAtMs = System.currentTimeMillis()
                    }
                }
            }
            mediaController?.let(::syncFromPlayer)
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            if (sideBFirstTrackId != null &&
                mediaItem?.mediaId == sideBFirstTrackId &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                sideBFirstTrackId = null
                controller.pause()
                controller.seekTo(0L)
                _snapshot.update { it.copy(flipPauseMessage = "Starting second half…") }
                flipJob?.cancel()
                flipJob = scope.launch {
                    delay(flipPauseDurationMs)
                    _snapshot.update { it.copy(flipPauseMessage = null) }
                    controller.play()
                }
                syncFromPlayer(controller)
                return
            }
            if (_sleepTimerOption.value == SleepTimerOption.END_OF_TRACK &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                controller.pause()
                controller.volume = 1f
                _sleepTimerOption.value = SleepTimerOption.OFF
                _sleepRemainingSec.value = null
                syncFromPlayer(controller)
                return
            }
            val cfSec = _crossfadeSeconds.value
            if (cfSec > 0 &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) &&
                controller.playWhenReady
            ) {
                startFadeIn(controller, (cfSec * 450L).coerceAtLeast(450L))
            } else {
                fadeInJob?.cancel()
                controller.volume = 1f
            }
            syncFromPlayer(controller)
            val id = mediaItem?.mediaId
            val active = activeQueue.firstOrNull { it.id == id }
            acousticsEngine.setAudiobookPlaybackActive(
                active?.sourceType == SourceType.AUDIOBOOK || id?.startsWith("ab_") == true
            )
            active?.let { onTrackStarted?.invoke(it) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            mediaController?.let(::syncFromPlayer)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            val curr = _snapshot.value.currentTrack
            if (playbackState == Player.STATE_ENDED &&
                curr?.sourceType == SourceType.RADIO &&
                curr.streamChannelId != null &&
                // A countdown timer must not stop the radio early; it pauses by itself when due.
                _sleepTimerOption.value != SleepTimerOption.END_OF_TRACK
            ) {
                // Continuous radio: re-prepare item to fetch the next 27-min FLAC block cleanly
                controller.seekTo(0L)
                controller.prepare()
                controller.play()
                return
            }
            if (playbackState == Player.STATE_ENDED && _sleepTimerOption.value == SleepTimerOption.END_OF_TRACK) {
                controller.pause()
                _sleepTimerOption.value = SleepTimerOption.OFF
                _sleepRemainingSec.value = null
            }
            syncFromPlayer(controller)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val curr = _snapshot.value.currentTrack ?: return
            if (curr.sourceType != SourceType.RADIO || curr.streamChannelId != null) return
            val liveTitle = mediaMetadata.title?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: return
            val liveArtist = mediaMetadata.artist?.toString()?.trim()?.takeIf { it.isNotBlank() }
            val stationTrack = activeQueue.firstOrNull { it.id == curr.id }
            val stationTitle = stationTrack?.title ?: curr.yearLabel.ifBlank { curr.album }
            val nextArtist = liveArtist ?: stationTitle.substringBefore(" ·").trim()
            _snapshot.update { snap ->
                snap.copy(
                    currentTrack = curr.copy(
                        title = liveTitle,
                        artist = nextArtist,
                        album = stationTitle,
                        catalogNumber = stationTrack?.catalogNumber ?: curr.catalogNumber,
                        yearLabel = stationTitle,
                        linerNote = "Live broadcast, $liveTitle"
                    )
                )
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            mediaController?.let(::syncFromPlayer)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            mediaController?.let(::syncFromPlayer)
        }

        override fun onPlayerError(error: PlaybackException) {
            val msg = error.cause?.message ?: error.message ?: "Playback error"
            _snapshot.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = msg
                )
            }
            val failedId = mediaController?.currentMediaItem?.mediaId ?: return
            scope.launch {
                // The service tries a stream once more by itself; the song is given up only if that fails too.
                delay(700L)
                val controller = mediaController ?: return@launch
                if (controller.playerError != null && controller.currentMediaItem?.mediaId == failedId) {
                    _failedTracks.tryEmit(failedId)
                }
            }
        }
    }

    private fun syncFromPlayer(controller: MediaController) {
        val currentId = controller.currentMediaItem?.mediaId
        val prev = _snapshot.value.currentTrack
        val baseTrack = activeQueue.firstOrNull { it.id == currentId } ?: prev
        // Preserve resolved live radio track/artist cue across play/pause state transitions
        val matched = if (baseTrack != null && prev != null && baseTrack.id == prev.id && baseTrack.sourceType == SourceType.RADIO) {
            prev
        } else {
            baseTrack
        }
        val dur = controller.duration.takeIf { it > 0L } ?: matched?.durationMs ?: 0L
        val pos = controller.currentPosition.coerceAtLeast(0L)
        _positionMs.value = pos
        _snapshot.update {
            it.copy(
                currentTrack = matched,
                queue = activeQueue,
                isPlaying = controller.isPlaying,
                positionMs = pos,
                durationMs = dur,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING && controller.playWhenReady,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatOne = controller.repeatMode == Player.REPEAT_MODE_ONE,
                repeatMode = controller.repeatMode
            )
        }
        ShabekiWidgetProvider.updateTrackState(context, matched, controller.isPlaying)
    }

    private fun isLikelyRemoteStream(track: Track): Boolean {
        if (track.sourceType == SourceType.LOCAL) return false
        val uri = track.mediaUri
        return !uri.startsWith("file://", ignoreCase = true) &&
            !uri.startsWith("content://", ignoreCase = true)
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (true) {
                val cfSec = _crossfadeSeconds.value
                mediaController?.let { controller ->
                    if (controller.isPlaying) {
                        val pos = controller.currentPosition.coerceAtLeast(0L)
                        _positionMs.value = pos
                        val dur = controller.duration
                        if (dur > 0L && dur != _snapshot.value.durationMs) {
                            _snapshot.update { it.copy(durationMs = dur) }
                        }
                        val curr = _snapshot.value.currentTrack
                        val chanId = curr?.streamChannelId
                        if (curr?.sourceType == SourceType.RADIO && chanId != null) {
                            val cue = radioProvider.currentCueFor(chanId, pos)
                            if (cue != null) {
                                val stationTrack = activeQueue.firstOrNull { it.id == curr.id }
                                val stationTitle = stationTrack?.title ?: curr.yearLabel.ifBlank { "Radio Paradise" }
                                val stationCatalog = stationTrack?.catalogNumber ?: curr.catalogNumber
                                val cueTitle = cue.title.trim()
                                val cueArtist = cue.artist.trim().ifBlank { stationTitle }
                                val cueAlbum = cue.album.trim()
                                    .takeIf { it.isNotBlank() && !it.equals("FLAC Stream", ignoreCase = true) }
                                    ?: stationTitle
                                val nextArtwork = cue.artworkUri ?: stationTrack?.artworkUri ?: curr.artworkUri
                                if (curr.title != cueTitle || curr.artist != cueArtist || curr.album != cueAlbum || curr.artworkUri != nextArtwork) {
                                    _snapshot.update { snap ->
                                        snap.copy(
                                            currentTrack = curr.copy(
                                                title = cueTitle,
                                                artist = cueArtist,
                                                album = cueAlbum,
                                                catalogNumber = stationCatalog,
                                                yearLabel = stationTitle,
                                                artworkUri = nextArtwork
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        if (cfSec > 0 &&
                            dur > cfSec * 2000L &&
                            controller.hasNextMediaItem() &&
                            controller.repeatMode != Player.REPEAT_MODE_ONE
                        ) {
                            val remMs = (dur - pos).coerceAtLeast(0L)
                            val fadeWindowMs = cfSec * 1000L
                            if (remMs in 1L..fadeWindowMs) {
                                fadeInJob?.cancel()
                                val gain = (remMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.08f, 1f)
                                controller.volume = gain
                            } else if (fadeInJob?.isActive != true && controller.volume != 1f) {
                                controller.volume = 1f
                            }
                        } else if (fadeInJob?.isActive != true && controller.volume != 1f) {
                            controller.volume = 1f
                        }
                    }
                }
                delay(if (cfSec > 0) 150L else 300L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    companion object {
        @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
        fun trackToMediaItem(track: Track): MediaItem {
            val extras = Bundle().apply {
                putString("source_type", track.sourceType.name)
                putString("catalog_number", track.catalogNumber)
                putString("track_title", track.title)
                putString("track_artist", track.artist)
                putLong("track_duration_ms", track.durationMs)
                track.ytmVideoId?.let { putString("ytm_video_id", it) }
                track.offlineCacheKey?.let { putString("offline_cache_key", it) }
                track.localFilePath?.let { putString("local_file_path", it) }
                track.replayGain?.let { rg ->
                    rg.trackGainDb?.let { putFloat("rg_track_db", it) }
                    rg.albumGainDb?.let { putFloat("rg_album_db", it) }
                    putFloat("rg_track_peak", rg.trackPeak)
                    putFloat("rg_album_peak", rg.albumPeak)
                }
            }
            val artworkUri = track.artworkUri?.let(Uri::parse)

            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(artworkUri)
                .setExtras(extras)
                .build()

            val cacheKey = when {
                track.isLiveStream || track.sourceType == SourceType.RADIO -> "live_${track.id}"
                !track.ytmVideoId.isNullOrBlank() -> "ytm_${track.ytmVideoId}"
                track.sourceType == SourceType.NAVIDROME -> {
                    val songId = com.shabeki.player.data.source.NavidromeProvider.parseSongIdFromSymbolicUri(track.mediaUri)
                        ?: track.id.removePrefix("nd_")
                    "nd_$songId"
                }
                track.mediaUri.startsWith("http", true) -> "stream_${track.id}"
                else -> null
            }

            val effectiveMediaUri = track.mediaUri.ifBlank {
                if (track.sourceType == SourceType.YTM && track.ytmVideoId.isNullOrBlank() && track.title.isNotBlank()) {
                    com.shabeki.player.data.source.HotChartsProvider.buildYtmSearchUri(track.title, track.artist)
                } else {
                    track.mediaUri
                }
            }

            return MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(effectiveMediaUri)
                .apply { if (cacheKey != null) setCustomCacheKey(cacheKey) }
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
