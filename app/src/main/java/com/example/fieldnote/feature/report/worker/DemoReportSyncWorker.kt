package com.example.fieldnote.feature.report.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.fieldnote.feature.report.data.local.ReportDatabaseProvide
import com.parse.ParseACL
import com.parse.ParseException
import com.parse.ParseFile
import com.parse.ParseObject
import com.parse.ParseQuery
import com.parse.ParseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class DemoReportSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context,params) {


    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val reportId = inputData.getLong(KEY_REPORT_ID, -1L)

        if (reportId <= 0) return@withContext Result.failure()

        val dao = ReportDatabaseProvide.reportsDatabase(applicationContext).reportDao()
        val report = dao.getPendingReport(reportId) ?: return@withContext Result.success()
        val submissionId = report.submissionId ?: return@withContext Result.failure()
        val user = ParseUser.getCurrentUser()

        try {
            val existing = ParseQuery.getQuery<ParseObject>("Report")
                .whereEqualTo("submissionId", submissionId)
                .setLimit(1)
                .find()
                .firstOrNull()

            val savedReport = existing ?: ParseObject("Report").apply {
                put("submissionId", submissionId)
                put("title", report.title)
                put("location", report.location)
                put("description", report.description)

                val paths = report.photoPaths.split(",").filter { it.isNotBlank() }
                paths.forEachIndexed { index, path ->
                    val file = File(path)
                    if (file.exists()) {
                        val parseFile = ParseFile(file.name, file.readBytes())
                        put("photo${index + 1}", parseFile)
                    }
                }

                acl = ParseACL(user)
            }.also { it.save() }

            val objectId = savedReport.objectId ?: return@withContext Result.failure()
            Log.d("FieldNoteSync", "Report $reportId confirmed in Parse: $objectId")
            Result.success()
        } catch (e: ParseException) {
            Log.w("FieldNoteSync", "Parse did not confirm the report. Code: ${e.code}")
            Result.failure()
        }
    }


    companion object {
        private const val TAG = "FieldNoteSync"
        const val WORK_TAG = "parse-report-sync"
        private const val KEY_REPORT_ID = "report_id"
        private const val KEY_REPORT_UPLOAD = "real_upload"

        fun enqueue(context: Context, reportId: Long) {
            val request = OneTimeWorkRequestBuilder<DemoReportSyncWorker>()
                .addTag(WORK_TAG)
                .setInputData(workDataOf(KEY_REPORT_ID to reportId, KEY_REPORT_UPLOAD to true))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            // Repeated taps don't enqueue a second unfinished job for this report.
            WorkManager
                .getInstance(context).enqueueUniqueWork(
                "parse-report-sync-$reportId",
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueAll(context: Context, reportIds: List<Long>) {
            reportIds.forEach { reportId -> enqueue(context, reportId) }
        }


    }

}
