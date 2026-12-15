package com.example.fieldnote.feature.report

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

class DemoReportSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context,params) {


    override suspend fun doWork(): Result {
        val reportId = inputData.getLong(KEY_REPORT_ID, -1L)

        Log.d(TAG, "Started demo sync for report $reportId")

        // Simulate an upload response. No network request is sent.
        delay(1_000.milliseconds)

        val dao = ReportDatabaseProvide
            .reportsDatabase(applicationContext)
            .reportDao()
        val changed = dao.markReportSynced(reportId)

        Log.d(TAG, "Demo finished. Updated rows: $changed")
        return Result.success()
    }


    companion object {
        private const val TAG = "FieldNoteSync"
        private const val KEY_REPORT_ID = "report_id"

        fun enqueue(context: Context, reportId: Long) {
            val request = OneTimeWorkRequestBuilder<DemoReportSyncWorker>()
                .setInputData(workDataOf(KEY_REPORT_ID to reportId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            // Repeated taps don't enqueue a second unfinished job for this report.
            WorkManager
                .getInstance(context).enqueueUniqueWork(
                "demo-report-sync-$reportId",
                ExistingWorkPolicy.KEEP,
                request
            )
        }


    }

}