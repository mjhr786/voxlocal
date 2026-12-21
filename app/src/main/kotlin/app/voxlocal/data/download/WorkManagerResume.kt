package app.voxlocal.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.voxlocal.domain.download.UnattendedResume
import app.voxlocal.domain.model.ModelId

/** Unattended retry. A user who is watching the transfer uses the data-sync service instead. */
class WorkManagerResume(
    private val context: Context,
) : UnattendedResume {
    override fun schedule(modelId: ModelId) {
        val request = OneTimeWorkRequestBuilder<DownloadResumeWorker>()
            .setInputData(workDataOf(EXTRA_MODEL_ID to modelId.value))
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(modelId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}

internal fun workName(modelId: ModelId): String = "download:${modelId.value}"
