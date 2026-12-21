package app.voxlocal.domain.model

/** True when no speech session is running. The recorder is the first holder of this gate. */
fun interface InferenceGate {
    fun isIdle(): Boolean
}

object IdleInference : InferenceGate {
    override fun isIdle(): Boolean = true
}
