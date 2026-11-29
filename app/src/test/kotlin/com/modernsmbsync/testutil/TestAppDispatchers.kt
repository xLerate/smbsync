package com.modernsmbsync.testutil

import com.modernsmbsync.core.AppDispatchers
import kotlinx.coroutines.test.TestDispatcher

fun testAppDispatchers(dispatcher: TestDispatcher): AppDispatchers = AppDispatchers(
    main = dispatcher,
    io = dispatcher,
    default = dispatcher,
)
