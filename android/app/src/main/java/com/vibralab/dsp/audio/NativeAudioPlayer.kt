package com.vibralab.dsp.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

data class LocalTrack(
    val uriString: String,
    val title: String
)

data class PlayerUiState(
    val tracks: List<LocalTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isTestLoopPlaying: Boolean = false,
    val repeatOne: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val audioSessionId: Int = -1,
    val error: String? = null
) {
    val currentTrack: LocalTrack? get() = tracks.getOrNull(currentIndex)
}

/**
 * Pure native Android audio player:
 * 1) Primary path: MediaExtractor + MediaCodec -> RealTimeDspProcessor (stereo 16-bit PCM) -> AudioTrack
 *    so ALL 18 Woofer modes, harmonic WaveShaper drive, Resonance Tuner, Cabinet, Tremor LFO,
 *    Haas 3D Surround + Reverb, 16 Drums, 12 Cymbals, 24 Vocal controls, Parallel Sub/Vocal routing,
 *    Master NY Compressor, and 32-Band ISO EQ run with full web-grade fidelity on Android.
 * 2) Automatic fallback: MediaPlayer attached to SystemDspEngine hardware effects if a codec is unsupported.
 */
object NativeAudioPlayer {
    private const val PREFS = "vibralab_player_prefs"
    private const val KEY_TRACKS = "tracks_v1"
    private const val KEY_INDEX = "track_idx_v1"
    private const val KEY_REPEAT_ONE = "repeat_one_v1"
    private const val DSP_BLOCK_FRAMES = 2048

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dsp = RealTimeDspProcessor(44100)
    private val playGen = AtomicInteger(0)

    private var appContext: Context? = null
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var decodeJob: Job? = null
    private var testLoopJob: Job? = null
    private var activeTrack: AudioTrack? = null
    private var testTrack: AudioTrack? = null
    private var onSessionChanged: ((Int, Boolean) -> Unit)? = null

    @Volatile private var softwarePcmActive: Boolean = false
    @Volatile private var paused: Boolean = false
    @Volatile private var pendingSeekMs: Int = -1

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    fun isSoftwarePcmActive(): Boolean = softwarePcmActive

    fun init(context: Context, sessionListener: ((Int, Boolean) -> Unit)? = null) {
        appContext = context.applicationContext
        if (sessionListener != null) onSessionChanged = sessionListener
        if (_ui.value.tracks.isEmpty()) {
            loadLibrary()
        }
    }

    fun setSessionListener(listener: (Int, Boolean) -> Unit) {
        onSessionChanged = listener
        val currentSession = _ui.value.audioSessionId
        if (currentSession > 0) {
            listener(currentSession, softwarePcmActive)
        }
    }

    private fun loadLibrary() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TRACKS, null) ?: return
        val list = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(LocalTrack(o.optString("uri"), o.optString("title", "Pista ${i + 1}")))
                }
            }
        }.getOrDefault(emptyList())
        val idx = prefs.getInt(KEY_INDEX, if (list.isNotEmpty()) 0 else -1)
            .coerceIn(if (list.isEmpty()) -1 else 0, (list.size - 1).coerceAtLeast(-1))
        val rep = prefs.getBoolean(KEY_REPEAT_ONE, false)
        _ui.value = _ui.value.copy(tracks = list, currentIndex = idx, repeatOne = rep)
    }

    private fun saveLibrary() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray()
        _ui.value.tracks.forEach { t ->
            arr.put(JSONObject().apply {
                put("uri", t.uriString)
                put("title", t.title)
            })
        }
        prefs.edit()
            .putString(KEY_TRACKS, arr.toString())
            .putInt(KEY_INDEX, _ui.value.currentIndex)
            .putBoolean(KEY_REPEAT_ONE, _ui.value.repeatOne)
            .apply()
    }

    fun addTracks(uris: List<Uri>, autoPlayFirstNew: Boolean = true) {
        val ctx = appContext ?: return
        if (uris.isEmpty()) return
        val existing = _ui.value.tracks.map { it.uriString }.toSet()
        val added = mutableListOf<LocalTrack>()
        for (uri in uris) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val key = uri.toString()
            if (key !in existing) {
                added.add(LocalTrack(key, queryDisplayName(ctx, uri)))
            }
        }
        if (added.isEmpty()) return
        val startIdx = _ui.value.tracks.size
        val nextList = _ui.value.tracks + added
        _ui.value = _ui.value.copy(
            tracks = nextList,
            currentIndex = if (_ui.value.currentIndex < 0 || autoPlayFirstNew) startIdx else _ui.value.currentIndex,
            error = null
        )
        saveLibrary()
        if (autoPlayFirstNew) {
            playIndex(startIdx)
        }
    }

    fun removeTrack(index: Int) {
        val cur = _ui.value
        if (index !in cur.tracks.indices) return
        val nextList = cur.tracks.toMutableList().apply { removeAt(index) }
        val nextIdx = when {
            nextList.isEmpty() -> -1
            index == cur.currentIndex -> index.coerceAtMost(nextList.lastIndex)
            index < cur.currentIndex -> cur.currentIndex - 1
            else -> cur.currentIndex
        }
        if (index == cur.currentIndex) stopAllPlayback()
        _ui.value = cur.copy(tracks = nextList, currentIndex = nextIdx, positionMs = 0, durationMs = 0)
        saveLibrary()
    }

    fun toggleRepeatOne() {
        _ui.value = _ui.value.copy(repeatOne = !_ui.value.repeatOne)
        saveLibrary()
    }

    fun playIndex(index: Int) {
        val ctx = appContext ?: return
        val tracks = _ui.value.tracks
        if (index !in tracks.indices) return
        stopTestLoop()
        stopMediaPlayerOnly()
        stopDecodeJob()

        val gen = playGen.incrementAndGet()
        val track = tracks[index]
        paused = false
        pendingSeekMs = -1

        _ui.value = _ui.value.copy(
            currentIndex = index,
            isPlaying = true,
            isTestLoopPlaying = false,
            positionMs = 0,
            durationMs = 0,
            error = null
        )
        saveLibrary()

        decodeJob = scope.launch(Dispatchers.IO) {
            val handled = decodeAndPlayPcm(ctx, track, index, gen)
            if (!handled && gen == playGen.get()) {
                launch(Dispatchers.Main.immediate) {
                    if (gen == playGen.get()) {
                        playWithMediaPlayerFallback(ctx, track, index, gen)
                    }
                }
            }
        }
    }

    private fun decodeAndPlayPcm(ctx: Context, track: LocalTrack, index: Int, gen: Int): Boolean {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var outTrack: AudioTrack? = null
        var sessionId = -1
        var producedAnyAudio = false

        try {
            extractor = MediaExtractor()
            extractor.setDataSource(ctx, Uri.parse(track.uriString), null)

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return false

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(22050, 96000)
            } else 44100
            var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 2
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            val durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                (format.getLong(MediaFormat.KEY_DURATION) / 1000L).toInt().coerceAtLeast(0)
            } else 0

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            fun buildTrack(sr: Int, sid: Int): AudioTrack {
                val minBuf = AudioTrack.getMinBufferSize(
                    sr,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(DSP_BLOCK_FRAMES * 4)
                return AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf * 2, DSP_BLOCK_FRAMES * 8))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setSessionId(sid)
                    .build()
            }

            val audioManager = ctx.getSystemService(AudioManager::class.java)
            sessionId = audioManager?.generateAudioSessionId() ?: AudioManager.AUDIO_SESSION_ID_GENERATE
            outTrack = buildTrack(sampleRate, sessionId)
            activeTrack = outTrack

            dsp.setSampleRate(sampleRate)
            dsp.reset()

            softwarePcmActive = true
            onSessionChanged?.invoke(sessionId, true)
            DspForegroundService.start(ctx, DspForegroundService.ACTION_ATTACH_LOCAL_SESSION)

            _ui.value = _ui.value.copy(
                currentIndex = index,
                isPlaying = !paused,
                isTestLoopPlaying = false,
                durationMs = durationMs,
                positionMs = 0,
                audioSessionId = sessionId,
                error = null
            )

            outTrack.play()

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var lastUiMs = 0L
            var chunkBuf = ShortArray(DSP_BLOCK_FRAMES * 2)
            var currentPosMs = 0

            while (gen == playGen.get() && !sawOutputEos) {
                val reqSeek = pendingSeekMs
                if (reqSeek >= 0) {
                    pendingSeekMs = -1
                    val seekUs = reqSeek.toLong() * 1000L
                    runCatching {
                        codec.flush()
                        extractor.seekTo(seekUs, MediaExtractor.SEEK_SEEK_CLOSEST_SYNC)
                        outTrack?.pause()
                        outTrack?.flush()
                        dsp.reset()
                        if (!paused) outTrack?.play()
                        sawInputEos = false
                        sawOutputEos = false
                        currentPosMs = reqSeek
                        _ui.value = _ui.value.copy(positionMs = currentPosMs)
                    }
                }

                if (paused) {
                    runCatching {
                        if (outTrack?.playState == AudioTrack.PLAYSTATE_PLAYING) outTrack?.pause()
                    }
                    Thread.sleep(35L)
                    continue
                } else {
                    runCatching {
                        if (outTrack?.playState != AudioTrack.PLAYSTATE_PLAYING) outTrack?.play()
                    }
                }

                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(8000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 8000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val nf = codec.outputFormat
                        val newSr = if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            nf.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(22050, 96000)
                        } else sampleRate
                        if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && nf.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = nf.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        if (newSr != sampleRate) {
                            sampleRate = newSr
                            dsp.setSampleRate(sampleRate)
                            runCatching {
                                outTrack?.pause()
                                outTrack?.flush()
                                outTrack?.release()
                            }
                            outTrack = buildTrack(sampleRate, sessionId)
                            activeTrack = outTrack
                            if (!paused) outTrack?.play()
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 && gen == playGen.get()) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)

                            val stereoFrames: Int
                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatCount = bufferInfo.size / 4
                                val frames = floatCount / channelCount
                                if (frames > 0) {
                                    if (chunkBuf.size < frames * 2) chunkBuf = ShortArray(frames * 2)
                                    val fb = outBuf.asFloatBuffer()
                                    if (channelCount == 1) {
                                        for (f in 0 until frames) {
                                            val s = (fb.get(f).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                            chunkBuf[f * 2] = s
                                            chunkBuf[f * 2 + 1] = s
                                        }
                                    } else {
                                        for (f in 0 until frames) {
                                            val base = f * channelCount
                                            chunkBuf[f * 2] = (fb.get(base).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                            chunkBuf[f * 2 + 1] = (fb.get(base + 1).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                        }
                                    }
                                    stereoFrames = frames
                                } else stereoFrames = 0
                            } else {
                                val shortCount = bufferInfo.size / 2
                                val frames = shortCount / channelCount
                                if (frames > 0) {
                                    if (chunkBuf.size < frames * 2) chunkBuf = ShortArray(frames * 2)
                                    val sb = outBuf.asShortBuffer()
                                    if (channelCount == 2) {
                                        sb.get(chunkBuf, 0, frames * 2)
                                    } else if (channelCount == 1) {
                                        for (f in 0 until frames) {
                                            val s = sb.get(f)
                                            chunkBuf[f * 2] = s
                                            chunkBuf[f * 2 + 1] = s
                                        }
                                    } else {
                                        for (f in 0 until frames) {
                                            val base = f * channelCount
                                            chunkBuf[f * 2] = sb.get(base)
                                            chunkBuf[f * 2 + 1] = sb.get(base + 1)
                                        }
                                    }
                                    stereoFrames = frames
                                } else stereoFrames = 0
                            }

                            // Process through RealTimeDspProcessor in responsive blocks so every slider reacts immediately!
                            if (stereoFrames > 0) {
                                producedAnyAudio = true
                                var offset = 0
                                while (offset < stereoFrames && gen == playGen.get() && !paused) {
                                    val n = minOf(DSP_BLOCK_FRAMES, stereoFrames - offset)
                                    if (offset == 0 && n == stereoFrames) {
                                        dsp.processStereoPcm16(chunkBuf, n, DspRepository.state.value)
                                        outTrack?.write(chunkBuf, 0, n * 2)
                                    } else {
                                        val slice = chunkBuf.copyOfRange(offset * 2, (offset + n) * 2)
                                        dsp.processStereoPcm16(slice, n, DspRepository.state.value)
                                        outTrack?.write(slice, 0, n * 2)
                                    }
                                    offset += n
                                }
                            }

                            currentPosMs = (bufferInfo.presentationTimeUs / 1000L).toInt().coerceAtLeast(0)
                            val now = System.currentTimeMillis()
                            if (now - lastUiMs >= 250L) {
                                lastUiMs = now
                                _ui.value = _ui.value.copy(
                                    positionMs = currentPosMs.coerceAtMost(if (durationMs > 0) durationMs else currentPosMs),
                                    durationMs = durationMs
                                )
                            }
                        }

                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            if (sawOutputEos && gen == playGen.get()) {
                scope.launch(Dispatchers.Main.immediate) {
                    if (gen != playGen.get()) return@launch
                    if (_ui.value.repeatOne) {
                        playIndex(_ui.value.currentIndex)
                    } else if (_ui.value.tracks.isNotEmpty()) {
                        val next = (_ui.value.currentIndex + 1) % _ui.value.tracks.size
                        playIndex(next)
                    }
                }
            }
            return true
        } catch (_: Throwable) {
            return producedAnyAudio
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            if (activeTrack === outTrack) activeTrack = null
            runCatching { outTrack?.pause() }
            runCatching { outTrack?.flush() }
            runCatching { outTrack?.release() }
            if (gen == playGen.get()) {
                softwarePcmActive = false
                if (!producedAnyAudio) {
                    onSessionChanged?.invoke(-1, false)
                }
            }
        }
    }

    private fun playWithMediaPlayerFallback(ctx: Context, track: LocalTrack, index: Int, gen: Int) {
        softwarePcmActive = false
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(ctx, Uri.parse(track.uriString))
                setOnPreparedListener { player ->
                    if (gen != playGen.get()) {
                        runCatching { player.release() }
                        return@setOnPreparedListener
                    }
                    val sid = player.audioSessionId
                    broadcastSessionOpen(ctx, sid)
                    onSessionChanged?.invoke(sid, false)
                    DspForegroundService.start(ctx, DspForegroundService.ACTION_ATTACH_LOCAL_SESSION)
                    player.start()
                    _ui.value = _ui.value.copy(
                        currentIndex = index,
                        isPlaying = true,
                        isTestLoopPlaying = false,
                        durationMs = player.duration.coerceAtLeast(0),
                        positionMs = 0,
                        audioSessionId = sid,
                        error = null
                    )
                    saveLibrary()
                    startProgressPoller()
                }
                setOnCompletionListener {
                    if (_ui.value.repeatOne) {
                        playIndex(_ui.value.currentIndex)
                    } else if (_ui.value.tracks.isNotEmpty()) {
                        val next = (_ui.value.currentIndex + 1) % _ui.value.tracks.size
                        playIndex(next)
                    }
                }
                setOnErrorListener { _, what, extra ->
                    _ui.value = _ui.value.copy(isPlaying = false, error = "Error de reproducción ($what/$extra)")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            _ui.value = _ui.value.copy(isPlaying = false, error = "No se pudo abrir la canción: ${it.message}")
        }
    }

    fun togglePlayPause() {
        val cur = _ui.value
        if (cur.isTestLoopPlaying) {
            stopTestLoop()
            return
        }
        if (decodeJob?.isActive == true) {
            paused = !paused
            _ui.value = _ui.value.copy(isPlaying = !paused)
            return
        }
        val mp = mediaPlayer
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) {
                    mp.pause()
                    _ui.value = _ui.value.copy(isPlaying = false)
                } else {
                    mp.start()
                    _ui.value = _ui.value.copy(isPlaying = true)
                    startProgressPoller()
                }
            }
        } else if (cur.currentIndex in cur.tracks.indices) {
            playIndex(cur.currentIndex)
        } else if (cur.tracks.isNotEmpty()) {
            playIndex(0)
        }
    }

    fun next() {
        val tracks = _ui.value.tracks
        if (tracks.isEmpty()) return
        val next = if (_ui.value.currentIndex < 0) 0 else (_ui.value.currentIndex + 1) % tracks.size
        playIndex(next)
    }

    fun prev() {
        val tracks = _ui.value.tracks
        if (tracks.isEmpty()) return
        val prev = if (_ui.value.currentIndex <= 0) tracks.lastIndex else _ui.value.currentIndex - 1
        playIndex(prev)
    }

    fun seekTo(ms: Int) {
        val safe = ms.coerceIn(0, _ui.value.durationMs.coerceAtLeast(0))
        if (decodeJob?.isActive == true) {
            pendingSeekMs = safe
            _ui.value = _ui.value.copy(positionMs = safe)
            return
        }
        val mp = mediaPlayer ?: return
        runCatching {
            mp.seekTo(safe)
            _ui.value = _ui.value.copy(positionMs = safe)
        }
    }

    /**
     * Built-in stereo full-spectrum reference loop (38 Hz sub + punchy kick + snare + hi-hat + vocal chord)
     * processed directly through RealTimeDspProcessor so every single slider, woofer mode, harmonic drive,
     * Haas surround, reverb, drum/cymbal filter, vocal processor, compressor, and 32-band EQ is unmistakably audible!
     */
    fun toggleTestLoop() {
        if (_ui.value.isTestLoopPlaying) {
            stopTestLoop()
            return
        }
        val ctx = appContext ?: return
        stopMediaPlayerOnly()
        stopDecodeJob()

        val gen = playGen.incrementAndGet()
        val sampleRate = 44100
        val audioManager = ctx.getSystemService(AudioManager::class.java)
        val sessionId = audioManager?.generateAudioSessionId() ?: AudioManager.AUDIO_SESSION_ID_GENERATE

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setSessionId(sessionId)
                .build()
        }.getOrElse {
            _ui.value = _ui.value.copy(error = "No se pudo crear audio de prueba: ${it.message}")
            return
        }

        testTrack = track
        softwarePcmActive = true
        onSessionChanged?.invoke(sessionId, true)
        DspForegroundService.start(ctx, DspForegroundService.ACTION_ATTACH_LOCAL_SESSION)

        _ui.value = _ui.value.copy(
            isPlaying = false,
            isTestLoopPlaying = true,
            audioSessionId = sessionId,
            error = null
        )

        testLoopJob = scope.launch(Dispatchers.IO) {
            val blockSamples = DSP_BLOCK_FRAMES
            val pcm = ShortArray(blockSamples * 2)
            val loopLen = sampleRate * 2 // 2-second 120 BPM bar
            val stepLen = sampleRate / 4 // 16th-note = 125ms
            var samplePos = 0L
            val rng = Random(42)

            dsp.setSampleRate(sampleRate)
            dsp.reset()
            runCatching { track.play() }

            try {
                while (isActive && gen == playGen.get() && _ui.value.isTestLoopPlaying) {
                    for (i in 0 until blockSamples) {
                        val idxInLoop = (samplePos % loopLen).toInt()
                        val step = idxInLoop / stepLen
                        val stepT = (idxInLoop % stepLen).toDouble() / sampleRate
                        val globalT = samplePos.toDouble() / sampleRate

                        // 1) Sub-bass bed (38 Hz + subtle 76 Hz octave)
                        val sub = (sin(2.0 * PI * 38.0 * globalT) * 0.28 + sin(2.0 * PI * 76.0 * globalT) * 0.09)

                        // 2) Kick on beats 0, 2, 4, 6
                        val kickT = (idxInLoop % (sampleRate / 2)).toDouble() / sampleRate
                        val kickFreq = 46.0 + 130.0 * exp(-kickT * 28.0)
                        val kickEnv = exp(-kickT * 10.5)
                        val kick = sin(2.0 * PI * kickFreq * kickT) * kickEnv * 0.44

                        // 3) Snare / Caja on steps 2 & 6
                        val snare = if (step % 4 == 2) {
                            val env = exp(-stepT * 22.0)
                            val body = sin(2.0 * PI * 195.0 * stepT) * 0.22
                            val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.24
                            (body + noise) * env
                        } else 0.0

                        // 4) Crisp Hi-Hat every 16th
                        val hatEnv = exp(-stepT * (if (step % 2 == 0) 42.0 else 58.0))
                        val hat = (rng.nextDouble() * 2.0 - 1.0) * hatEnv * 0.085

                        // 5) Vocal-range warm harmonic chord (440 + 1320 + 2640 Hz)
                        val vocalPad = (
                            sin(2.0 * PI * 440.0 * globalT) * 0.065 +
                                sin(2.0 * PI * 1320.0 * globalT) * 0.05 +
                                sin(2.0 * PI * 2640.0 * globalT) * 0.032
                            )

                        val mono = (sub + kick + snare + hat + vocalPad).coerceIn(-0.92, 0.92)
                        val panOffset = sin(globalT * 1.4) * 0.14
                        val left = (mono * (1.0 - panOffset) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                        val right = (mono * (1.0 + panOffset) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                        pcm[i * 2] = left
                        pcm[i * 2 + 1] = right
                        samplePos++
                    }

                    // Run EVERY block through the full real-time Kotlin DSP mastering engine!
                    dsp.processStereoPcm16(pcm, blockSamples, DspRepository.state.value)

                    val written = runCatching { track.write(pcm, 0, pcm.size) }.getOrDefault(-1)
                    if (written < 0) break
                }
            } finally {
                if (gen == playGen.get()) {
                    softwarePcmActive = false
                }
            }
        }
    }

    private fun stopAllPlayback() {
        playGen.incrementAndGet()
        stopTestLoop()
        stopDecodeJob()
        stopMediaPlayerOnly()
    }

    private fun stopDecodeJob() {
        decodeJob?.cancel()
        decodeJob = null
        paused = false
        pendingSeekMs = -1
        val t = activeTrack
        activeTrack = null
        if (t != null) {
            runCatching { t.pause() }
            runCatching { t.flush() }
            runCatching { t.release() }
        }
        softwarePcmActive = false
    }

    private fun stopTestLoop() {
        testLoopJob?.cancel()
        testLoopJob = null
        val t = testTrack
        testTrack = null
        if (t != null) {
            runCatching { t.pause() }
            runCatching { t.flush() }
            runCatching { t.release() }
        }
        if (_ui.value.isTestLoopPlaying) {
            softwarePcmActive = false
            _ui.value = _ui.value.copy(isTestLoopPlaying = false, audioSessionId = -1)
            onSessionChanged?.invoke(-1, false)
        }
    }

    private fun stopMediaPlayerOnly() {
        val prevSid = _ui.value.audioSessionId
        progressJob?.cancel()
        progressJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        if (_ui.value.isPlaying && !softwarePcmActive) {
            appContext?.let { broadcastSessionClose(it, prevSid) }
            _ui.value = _ui.value.copy(isPlaying = false, audioSessionId = -1)
            onSessionChanged?.invoke(-1, false)
        }
    }

    private fun broadcastSessionOpen(ctx: Context, sessionId: Int) {
        if (sessionId <= 0) return
        runCatching {
            ctx.sendBroadcast(
                Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, ctx.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
            )
        }
    }

    private fun broadcastSessionClose(ctx: Context, sessionId: Int) {
        if (sessionId <= 0) return
        runCatching {
            ctx.sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, ctx.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
            )
        }
    }

    private fun startProgressPoller() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                val dur = runCatching { mp.duration }.getOrDefault(_ui.value.durationMs)
                _ui.value = _ui.value.copy(positionMs = pos, durationMs = dur.coerceAtLeast(0))
                delay(280L)
            }
        }
    }

    private fun queryDisplayName(ctx: Context, uri: Uri): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx).substringBeforeLast('.')
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Canción"
    }
}
