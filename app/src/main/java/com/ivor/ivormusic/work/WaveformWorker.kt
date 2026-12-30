package com.ivor.ivormusic.work

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ivor.ivormusic.data.DownloadRepository
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.WaveformAnalyzer
import com.ivor.ivormusic.data.WaveformStore

/**
 * Measures the downloads that have no waveform yet, while the phone charges.
 *
 * A new download is measured when it lands. These are the ones from before that, or from while
 * the waveform bar was off: possibly hundreds, which is minutes of decoding that belongs on a
 * charger rather than in the first seconds of each song. Each one is saved as it is done, so a
 * run Android cuts short goes on from there.
 */
class WaveformWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    @OptIn(UnstableApi::class)
    override suspend fun doWork(): Result {
        DownloadRepository.getInstance(applicationContext).downloadedSongs.value.forEach { song ->
            // Read each time: the bar can be switched off half way through.
            if (!ThemePreferences.isWaveformSeekBar(applicationContext)) return Result.success()
            val uri = song.uri ?: return@forEach
            if (WaveformStore.isComplete(applicationContext, song.id)) return@forEach
            WaveformAnalyzer.prepare(applicationContext, song.id, uri)
        }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "koda_waveforms"

        /** Asked for whenever playback starts with the bar on; a run with nothing to do is brief. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<WaveformWorker>()
                .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
