package app.voxlocal.domain.model

data class FileFacts(
    val exists: Boolean,
    val lengthBytes: Long,
    val sha256Hex: String?,
    val relativePath: String?,
) {
    companion object {
        val Missing = FileFacts(exists = false, lengthBytes = 0, sha256Hex = null, relativePath = null)
    }
}

/** Reads and deletes only the managed model paths. It does not open a socket. */
interface ModelFileStore {
    fun inspect(modelId: ModelId, relativePath: String?): FileFacts

    fun deleteManaged(modelId: ModelId)

    /** Removes the incoming partial only. A verified final file stays. */
    fun deletePartial(modelId: ModelId)

    /** Canonical path of the managed final file, or null when that file is absent. */
    fun absoluteFinal(modelId: ModelId): String?
}

object ModelPaths {
    fun finalRelative(id: ModelId): String = "models/${id.value}.gguf"

    fun partialRelative(id: ModelId): String = "models/incoming/${id.value}.partial"
}
