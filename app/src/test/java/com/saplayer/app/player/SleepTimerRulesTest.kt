package com.saplayer.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerRulesTest {

    @Test
    fun clampsMinutesAndSongCounts() {
        assertEquals(1, SleepTimerRules.clampMinutes(-5))
        assertEquals(15, SleepTimerRules.clampMinutes(15))
        assertEquals(720, SleepTimerRules.clampMinutes(9999))
        assertEquals(1, SleepTimerRules.clampSongCount(0))
        assertEquals(99, SleepTimerRules.clampSongCount(500))
    }

    @Test
    fun parsesCustomInputsSafely() {
        assertEquals(10, SleepTimerRules.parseMinutesInput("10"))
        assertEquals(10, SleepTimerRules.parseMinutesInput(" 10 "))
        assertEquals(720, SleepTimerRules.parseMinutesInput("9999"))
        assertEquals(null, SleepTimerRules.parseMinutesInput(""))
        assertEquals(null, SleepTimerRules.parseMinutesInput("0"))
        assertEquals(null, SleepTimerRules.parseMinutesInput("-3"))
        assertEquals(null, SleepTimerRules.parseMinutesInput("abc"))
        assertEquals(3, SleepTimerRules.parseSongCountInput("3"))
        assertEquals(99, SleepTimerRules.parseSongCountInput("1000"))
        assertEquals(null, SleepTimerRules.parseSongCountInput("0"))
    }

    @Test
    fun remainingMsNeverGoesNegative() {
        assertEquals(5_000L, SleepTimerRules.remainingMs(10_000L, 5_000L))
        assertEquals(0L, SleepTimerRules.remainingMs(10_000L, 15_000L))
        assertEquals(10_000L, SleepTimerRules.remainingMs(10_000L, -20L))
    }

    @Test
    fun countdownGainFadesOnlyInFinalWindow() {
        assertEquals(1f, SleepTimerRules.countdownGain(60_000L), 0.0001f)
        assertEquals(1f, SleepTimerRules.countdownGain(SleepTimerRules.FADE_OUT_DURATION_MS), 0.0001f)
        assertEquals(
            0.5f,
            SleepTimerRules.countdownGain(SleepTimerRules.FADE_OUT_DURATION_MS / 2),
            0.0001f,
        )
        assertEquals(0f, SleepTimerRules.countdownGain(0L), 0.0001f)
        assertEquals(0f, SleepTimerRules.countdownGain(-500L), 0.0001f)
    }

    @Test
    fun countdownDisplayRoundsUpAndFormats() {
        assertEquals(300L, SleepTimerRules.displaySeconds(300_000L))
        assertEquals(300L, SleepTimerRules.displaySeconds(299_750L))
        assertEquals(300L, SleepTimerRules.displaySeconds(299_001L))
        assertEquals(0L, SleepTimerRules.displaySeconds(0L))
        assertEquals("5:00", SleepTimerRules.formatCountdown(300_000L))
        assertEquals("0:01", SleepTimerRules.formatCountdown(250L))
        assertEquals("1:00:00", SleepTimerRules.formatCountdown(3_600_000L))
    }


    @Test
    fun snapsSliderAndExtendsRemainingMinutes() {
        assertEquals(5, SleepTimerRules.snapSliderMinutes(0f))
        assertEquals(30, SleepTimerRules.snapSliderMinutes(28f))
        assertEquals(30, SleepTimerRules.snapSliderMinutes(31f))
        assertEquals(120, SleepTimerRules.snapSliderMinutes(200f))
        assertEquals(4, SleepTimerRules.remainingMinutesRoundedUp(180_500L))
        assertEquals(0, SleepTimerRules.remainingMinutesRoundedUp(0L))
        assertEquals(35, SleepTimerRules.addMinutesToRemaining(1_800_000L, 5))
        assertEquals(720, SleepTimerRules.addMinutesToRemaining(719 * 60_000L, 5))
    }

    @Test
    fun countdownProgressTracksTotalAndRemaining() {
        assertEquals(0.5f, SleepTimerRules.countdownProgress(150_000L, 300_000L), 0.0001f)
        assertEquals(1f, SleepTimerRules.countdownProgress(400_000L, 300_000L), 0.0001f)
        assertEquals(0f, SleepTimerRules.countdownProgress(10_000L, 0L), 0.0001f)
    }

    @Test
    fun fadeOutFlagIsForwardedInCommands() {
        val controller = SleepTimerController()
        val commands = mutableListOf<SleepTimerCommand>()
        controller.setCommandHandler { commands.add(it) }
        controller.startCountdown(15, fadeOutEnabled = false)
        controller.stopAfterCurrentTrack(fadeOutEnabled = false)
        controller.stopAfterSongs(2, fadeOutEnabled = false)
        assertEquals(SleepTimerCommand.StartCountdown(15, false), commands[0])
        assertEquals(SleepTimerCommand.StopAfterCurrentTrack(false), commands[1])
        assertEquals(SleepTimerCommand.StopAfterSongs(2, false), commands[2])

        val active = SleepTimerState(
            type = SleepTimerType.COUNTDOWN,
            remainingMs = 120_000L,
            totalMs = 300_000L,
            fadeOutEnabled = false,
        )
        controller.updateState(active)
        assertEquals(300_000L, controller.state.value.totalMs)
        assertFalse(controller.state.value.fadeOutEnabled)
    }

    @Test
    fun controllerClampsCommandsAndTracksState() {
        val controller = SleepTimerController()
        val commands = mutableListOf<SleepTimerCommand>()
        controller.setCommandHandler { commands.add(it) }

        controller.startCountdown(0)
        controller.stopAfterSongs(1000)
        controller.stopAfterCurrentTrack()
        controller.cancel()

        assertEquals(SleepTimerCommand.StartCountdown(1, true), commands[0])
        assertEquals(SleepTimerCommand.StopAfterSongs(99, true), commands[1])
        assertEquals(SleepTimerCommand.StopAfterCurrentTrack(true), commands[2])
        assertEquals(SleepTimerCommand.Cancel, commands[3])

        val active = SleepTimerState(type = SleepTimerType.COUNTDOWN, remainingMs = 4_000L)
        controller.updateState(active)
        assertTrue(controller.state.value.isActive)
        assertEquals(4_000L, controller.state.value.remainingMs)

        controller.reset()
        assertFalse(controller.state.value.isActive)
        commands.clear()
        controller.startCountdown(5)
        assertTrue(commands.isEmpty())
    }
}
