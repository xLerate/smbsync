package com.modernsmbsync.ui.navigation

object Routes {
    const val HOME = "home"
    const val LOCAL_FOLDER = "local_folder"
    const val SMB_CONFIG = "smb_config"
    const val DESTINATION = "destination"
    const val REMOTE_FOLDER = "remote_folder"
    const val PATTERN = "pattern"
    const val FILTER = "filter"
    const val ABOUT = "about"
    const val COPY_PROGRESS = "copy_progress"
    const val ARG_OPERATION_ID = "operationId"
    const val SUMMARY = "summary/{$ARG_OPERATION_ID}"
    const val LOGS = "logs/{$ARG_OPERATION_ID}"

    fun summary(operationId: String) = "summary/$operationId"

    fun logs(operationId: String) = "logs/$operationId"
}
