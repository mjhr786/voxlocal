package app.voxlocal.data.catalog

import app.voxlocal.domain.download.UnattendedResume
import app.voxlocal.domain.model.ModelId

/** The downloader milestone replaces this binding. It does not open a socket. */
object NoNetworkResume : UnattendedResume {
    override fun schedule(modelId: ModelId) = Unit
}
