package app.voxlocal.data.download

import app.voxlocal.domain.download.DownloadCoordinator

/** The downloader bindings the service and the worker share. */
class DownloadRuntime(
    val coordinator: DownloadCoordinator,
    val executor: DownloadExecutor,
    val interactive: InteractiveDownload,
)
