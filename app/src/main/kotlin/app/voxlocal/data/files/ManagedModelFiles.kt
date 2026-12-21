package app.voxlocal.data.files

import android.os.StatFs
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelPaths
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/** Relative path of the copy kept while a verified replacement moves into place. */
internal fun managedBackupRelative(id: ModelId): String = "${ModelPaths.finalRelative(id)}.bak"

/**
 * Writes only under [root], which is `noBackupFilesDir`.
 * A verified file is replaced only after the new partial has been renamed into place.
 */
internal class ManagedModelFiles(
    private val root: File,
) {
    fun partial(id: ModelId): File = confined(ModelPaths.partialRelative(id))

    fun final(id: ModelId): File = confined(ModelPaths.finalRelative(id))

    fun availableBytes(): Long {
        if (!root.exists()) root.mkdirs()
        return StatFs(root.absolutePath).availableBytes
    }

    /**
     * Moves the partial to the final name on the same volume.
     * If a final file is already there, it is restored when the move fails.
     */
    fun promote(id: ModelId): Boolean {
        val source = partial(id)
        val target = final(id)
        if (!source.isFile) return false
        target.parentFile?.mkdirs()
        if (!target.exists()) {
            if (source.renameTo(target)) return true
            return copyThenDelete(source, target)
        }
        val backup = confined(managedBackupRelative(id))
        if (!target.renameTo(backup)) return false
        val moved = source.renameTo(target) || copyThenDelete(source, target)
        if (moved) {
            backup.delete()
            return target.isFile
        }
        if (!backup.renameTo(target)) {
            copyThenDelete(backup, target)
        }
        return false
    }

    private fun copyThenDelete(source: File, target: File): Boolean {
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }
        } catch (_: IOException) {
            target.delete()
            return false
        }
        if (!source.delete()) {
            target.delete()
            return false
        }
        return target.isFile
    }

    private fun confined(relative: String): File {
        val rootCanonical = root.canonicalFile
        val candidate = File(rootCanonical, relative).canonicalFile
        val rootPath = rootCanonical.path + File.separator
        if (candidate.path != rootCanonical.path && !candidate.path.startsWith(rootPath)) {
            error("Model path leaves the managed directory")
        }
        return candidate
    }
}
