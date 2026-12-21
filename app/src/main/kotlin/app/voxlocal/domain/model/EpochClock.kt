package app.voxlocal.domain.model

fun interface EpochClock {
    fun nowEpochMs(): Long
}

object SystemEpochClock : EpochClock {
    override fun nowEpochMs(): Long = System.currentTimeMillis()
}
