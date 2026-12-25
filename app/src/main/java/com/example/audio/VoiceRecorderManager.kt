package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "VoiceRecorderManager"

class VoiceRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentFile: File? = null
    private var recordingStartTime: Long = 0L
    private var meterJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val _playingVoiceId = MutableStateFlow<Long?>(null)
    val playingVoiceId: StateFlow<Long?> = _playingVoiceId.asStateFlow()

    fun startRecording(scope: CoroutineScope): Result<File> {
        return try {
            stopPlayback()
            val dir = File(context.filesDir, "voice_alarms").apply { if (!exists()) mkdirs() }
            val outFile = File(dir, "family_voice_${System.currentTimeMillis()}.m4a")
            currentFile = outFile

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }

            recorder = mr
            recordingStartTime = System.currentTimeMillis()
            _isRecording.value = true
            _elapsedSeconds.value = 0

            meterJob?.cancel()
            meterJob = scope.launch(Dispatchers.Default) {
                while (isActive && _isRecording.value) {
                    val maxAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    _amplitude.value = (maxAmp / 32767f).coerceIn(0.05f, 1f)
                    _elapsedSeconds.value = ((System.currentTimeMillis() - recordingStartTime) / 1000L).toInt()
                    delay(90L)
                }
            }

            Result.success(outFile)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            cleanupRecorder()
            Result.failure(e)
        }
    }

    fun stopRecording(): Pair<String, Int>? {
        val file = currentFile
        val duration = ((System.currentTimeMillis() - recordingStartTime) / 1000L).toInt().coerceAtLeast(1)
        return try {
            meterJob?.cancel()
            recorder?.apply {
                stop()
                reset()
                release()
            }
            recorder = null
            _isRecording.value = false
            _amplitude.value = 0f
            if (file != null && file.exists() && file.length() > 0L) {
                file.absolutePath to duration
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop recording cleanly", e)
            cleanupRecorder()
            file?.delete()
            null
        }
    }

    fun playFile(voiceId: Long, filePath: String, useAlarmStream: Boolean = false, onFinished: (() -> Unit)? = null) {
        stopPlayback()
        val file = File(filePath)
        if (!file.exists()) {
            onFinished?.invoke()
            return
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (useAlarmStream) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _playingVoiceId.value = null
                    it.release()
                    if (player === it) player = null
                    onFinished?.invoke()
                }
                setOnErrorListener { mediaPlayer, _, _ ->
                    _playingVoiceId.value = null
                    mediaPlayer.release()
                    if (player === mediaPlayer) player = null
                    onFinished?.invoke()
                    true
                }
                prepare()
                start()
            }
            player = mp
            _playingVoiceId.value = voiceId
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play voice file", e)
            _playingVoiceId.value = null
            onFinished?.invoke()
        }
    }

    fun stopPlayback() {
        runCatching {
            player?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        player = null
        _playingVoiceId.value = null
    }

    private fun cleanupRecorder() {
        meterJob?.cancel()
        runCatching {
            recorder?.reset()
            recorder?.release()
        }
        recorder = null
        _isRecording.value = false
        _amplitude.value = 0f
    }

    fun release() {
        cleanupRecorder()
        stopPlayback()
    }
}
