package com.saplayer.app.domain

import com.saplayer.app.domain.model.RecentAppsAction
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentAppsActionTest {

    @Test
    fun defaultsToPauseForMissingOrUnknownKey() {
        assertEquals(RecentAppsAction.PAUSE, RecentAppsAction.fromKey(null))
        assertEquals(RecentAppsAction.PAUSE, RecentAppsAction.fromKey(""))
        assertEquals(RecentAppsAction.PAUSE, RecentAppsAction.fromKey("unknown"))
        assertEquals(RecentAppsAction.PAUSE, RecentAppsAction.fromKey("pause"))
        assertEquals(RecentAppsAction.STOP, RecentAppsAction.fromKey("stop"))
        assertEquals(RecentAppsAction.CONTINUE, RecentAppsAction.fromKey("continue"))
    }
}
