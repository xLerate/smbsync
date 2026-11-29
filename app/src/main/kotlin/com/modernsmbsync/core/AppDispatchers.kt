package com.modernsmbsync.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

data class AppDispatchers(val main: CoroutineDispatcher, val io: CoroutineDispatcher, val default: CoroutineDispatcher)

fun defaultAppDispatchers(): AppDispatchers = AppDispatchers(
    main = Dispatchers.Main,
    io = Dispatchers.IO,
    default = Dispatchers.Default,
)
