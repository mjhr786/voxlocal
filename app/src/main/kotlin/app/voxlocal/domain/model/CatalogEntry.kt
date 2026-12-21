package app.voxlocal.domain.model

enum class ModelRole {
    Speech,
    Polish,
}

data class CatalogEntry(
    val id: ModelId,
    val displayName: String,
    val version: String,
    val languages: List<String>,
    val role: ModelRole,
    val format: ModelFormat,
    val engineId: String,
    val url: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val licenseName: String,
    val attribution: String,
    val minimumRamBytes: Long,
    val abi: String,
    val isFixture: Boolean,
)

interface ModelCatalog {
    val entries: List<CatalogEntry>

    fun find(id: ModelId): CatalogEntry? = entries.firstOrNull { it.id == id }
}
