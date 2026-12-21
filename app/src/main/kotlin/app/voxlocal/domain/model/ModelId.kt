package app.voxlocal.domain.model

/** Catalog id. This is the only model identifier that logs may carry. */
@JvmInline
value class ModelId(val value: String) {
    init {
        require(value.isNotEmpty())
        require(value.none { it == '/' || it == '\\' || it == ':' || it == '\u0000' })
        require(value != "." && value != "..")
        require(!value.contains(".."))
    }
}
