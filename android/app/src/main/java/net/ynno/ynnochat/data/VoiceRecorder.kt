package net.ynno.ynnochat.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/**
 * Запись голосовых сообщений в m4a (AAC, моно).
 *
 * Файл создаётся в кэше приложения и удаляется после отправки или отмены.
 * Шифрование происходит позже, в общем медиа-пайплайне: сервер получает
 * только шифротекст.
 */
class VoiceRecorder(private val context: Context) {

    data class Active(val file: File, val startedAt: Long)

    data class Result(val file: File, val durationMs: Long)

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    fun start(): Active {
        cancel()
        val dir = File(context.cacheDir, "voice").apply { mkdirs() }
        val target = File(dir, "voice-${System.currentTimeMillis()}.m4a")
        val mediaRecorder = createRecorder()
        try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioChannels(1)
            mediaRecorder.setAudioSamplingRate(44_100)
            mediaRecorder.setAudioEncodingBitRate(64_000)
            mediaRecorder.setOutputFile(target.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
        } catch (error: Throwable) {
            runCatching { mediaRecorder.release() }
            target.delete()
            throw error
        }
        recorder = mediaRecorder
        file = target
        startedAt = SystemClock.elapsedRealtime()
        return Active(target, startedAt)
    }

    /**
     * Останавливает запись. Слишком короткие или пустые файлы не отправляются.
     */
    fun stop(): Result? {
        val mediaRecorder = recorder ?: return null
        val target = file
        val duration = if (startedAt > 0L) SystemClock.elapsedRealtime() - startedAt else 0L
        recorder = null
        file = null
        startedAt = 0L

        val stopped = runCatching { mediaRecorder.stop() }.isSuccess
        runCatching { mediaRecorder.release() }
        if (!stopped || target == null || !target.exists() || target.length() < MIN_FILE_BYTES) {
            target?.delete()
            return null
        }
        return Result(target, duration.coerceAtLeast(0L))
    }

    /** Отменяет запись и удаляет временный файл. */
    fun cancel() {
        val mediaRecorder = recorder
        val target = file
        recorder = null
        file = null
        startedAt = 0L
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        target?.delete()
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }

    companion object {
        private const val MIN_FILE_BYTES = 512L
    }
}
