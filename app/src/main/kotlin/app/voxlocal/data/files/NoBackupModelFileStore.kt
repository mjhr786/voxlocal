package app.voxlocal.data.files

import app.voxlocal.domain.model.FileFacts
import app.voxlocal.domain.model.ModelFileStore
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelPaths
import java.io.File
import java.security.MessageDigest

class NoBackupModelFileStore(
    private val root: File,
) : ModelFileStore {
    @Suppress("UNUSED_PARAMETER")
    override fun inspect(modelId: ModelId, relativePath: String?): FileFacts {
        // The stored path is not opened. A row cannot point the hash outside the managed tree.
        return inspectCanonical(ModelPaths.finalRelative(modelId))
    }

    private fun inspectCanonical(canonical: String): FileFacts {
        val file = resolve(canonical) ?: return FileFacts.Missing
        if (!file.isFile) return FileFacts.Missing
        return FileFacts(
            exists = true,
            lengthBytes = file.length(),
            sha256Hex = sha256Hex(file),
            relativePath = canonical,
        )
    }

    override fun deleteManaged(modelId: ModelId) {
        resolve(ModelPaths.finalRelative(modelId))?.delete()
        resolve(managedBackupRelative(modelId))?.delete()
        resolve(ModelPaths.partialRelative(modelId))?.delete()
    }

    override fun deletePartial(modelId: ModelId) {
        resolve(ModelPaths.partialRelative(modelId))?.delete()
    }

    override fun absoluteFinal(modelId: ModelId): String? {
        val file = resolve(ModelPaths.finalRelative(modelId)) ?: return null
        if (!file.isFile) return null
        return file.path
    }

    private fun resolve(relative: String): File? {
        val rootCanonical = root.canonicalFile
        val candidate = File(rootCanonical, relative).canonicalFile
        val rootPath = rootCanonical.path + File.separator
        if (candidate.path != rootCanonical.path && !candidate.path.startsWith(rootPath)) return null
        return candidate
    }
}

internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
}
