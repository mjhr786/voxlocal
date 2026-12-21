package app.voxlocal.engine

import app.voxlocal.domain.audio.ElapsedClock
import app.voxlocal.domain.settings.SettingsRepository
import app.voxlocal.domain.text.DeterministicPolish
import app.voxlocal.domain.text.TextPolish

/** Binds deterministic cleanup until a measured language model exists. */
class UnavailableTextPolish(
    settings: SettingsRepository,
    clock: ElapsedClock,
) : TextPolish by DeterministicPolish(settings, clock)
