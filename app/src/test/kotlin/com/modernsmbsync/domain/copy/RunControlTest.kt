package com.modernsmbsync.domain.copy

import org.junit.Assert.assertEquals
import org.junit.Test

class RunControlTest {
    private val control = RunControl()

    @Test
    fun pauseAndResumeToggleBetweenRunAndPause() {
        control.pause()
        assertEquals(RunCommand.PAUSE, control.command.value)
        control.resume()
        assertEquals(RunCommand.RUN, control.command.value)
    }

    @Test
    fun stopWinsFromRunAndPauseAndIsFinal() {
        control.stop()
        assertEquals(RunCommand.STOP, control.command.value)
        control.stop()
        control.pause()
        control.resume()
        assertEquals(RunCommand.STOP, control.command.value)

        control.reset()
        control.pause()
        control.stop()
        assertEquals(RunCommand.STOP, control.command.value)
    }

    @Test
    fun resumeWhileRunningChangesNothing() {
        control.resume()
        assertEquals(RunCommand.RUN, control.command.value)
    }

    @Test
    fun resetStartsANewRun() {
        control.pause()
        control.reset()
        assertEquals(RunCommand.RUN, control.command.value)
    }
}
