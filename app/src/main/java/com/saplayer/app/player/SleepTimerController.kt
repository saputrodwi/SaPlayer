package com.saplayer.app.player

import androidx.compose.runtime.Immutable
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SleepTimerType {
    OFF,
    COUNTDOWN,
    AFTER_CURRENT_TRACK,
    AFTER_SONGS,
}

@Immutable
data class SleepTimerState(
    val type: SleepTimerType = SleepTimerType.OFF,
    val remainingMs: Long = 0L,
    val remainingSongs: Int = 0,
) {
    val isActive: Boolean get() = type != SleepTimerType.OFF
}

sealed interface SleepTimerCommand {
    data class StartCountdown(val minutes: Int) : SleepTimerCommand
    data object StopAfterCurrentTrack : SleepTimerCommand
    data class StopAfterSongs(val count: Int) : SleepTimerCommand
    data object Cancel : SleepTimerCommand
}

/**
 * Shares sleep timer state and commands between the playback service (which owns the countdown
 * and the player) and the UI in the same process.
 */
@Singleton
class SleepTimerController @Inject constructor() {

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private val lock = Any()
    private var commandHandler: ((SleepTimerCommand) -> Unit)? = null

    fun setCommandHandler(handler: ((SleepTimerCommand) -> Unit)?) {
        synchronized(lock) {
            commandHandler = handler
        }
    }

    fun startCountdown(minutes: Int) {
        dispatch(SleepTimerCommand.StartCountdown(SleepTimerRules.clampMinutes(minutes)))
    }

    fun stopAfterCurrentTrack() {
        dispatch(SleepTimerCommand.StopAfterCurrentTrack)
    }

    fun stopAfterSongs(count: Int) {
        dispatch(SleepTimerCommand.StopAfterSongs(SleepTimerRules.clampSongCount(count)))
    }

    fun cancel() {
        dispatch(SleepTimerCommand.Cancel)
    }

    fun updateState(state: SleepTimerState) {
        _state.value = state
    }

    fun reset() {
        synchronized(lock) {
            commandHandler = null
        }
        _state.value = SleepTimerState()
    }

    private fun dispatch(command: SleepTimerCommand) {
        val handler = synchronized(lock) { commandHandler }
        handler?.invoke(command)
    }
}
