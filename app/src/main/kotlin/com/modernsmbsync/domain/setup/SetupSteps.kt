package com.modernsmbsync.domain.setup

import com.modernsmbsync.domain.model.SmbConnection

enum class SetupStep { LOCAL_FOLDER, DESTINATION, COPY }

enum class StepState { READY, NEEDS_ATTENTION, NOT_SET, BLOCKED }

/** Derives the home setup steps (data-model.md › SetupStep); [local] is the local folder step's state. */
fun setupSteps(
    local: StepState,
    connection: SmbConnection?,
    hasPassword: Boolean,
    isOnline: Boolean,
): Map<SetupStep, StepState> {
    val destination = when {
        connection == null -> StepState.NOT_SET
        !hasPassword || !connection.remoteFolderSelected -> StepState.NEEDS_ATTENTION
        else -> StepState.READY
    }
    val copy = when {
        local != StepState.READY || destination != StepState.READY -> StepState.BLOCKED
        !isOnline -> StepState.NEEDS_ATTENTION
        else -> StepState.READY
    }
    return mapOf(SetupStep.LOCAL_FOLDER to local, SetupStep.DESTINATION to destination, SetupStep.COPY to copy)
}
