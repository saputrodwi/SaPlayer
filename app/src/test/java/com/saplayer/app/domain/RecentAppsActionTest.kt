package com.saplayer.app.domain

import com.saplayer.app.domain.model.AudioSettings
import com.saplayer.app.domain.model.RecentAppsAction
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentAppsActionTest {

    @Test
    fun defaultsToStopForMissingOrUnknownKey() {
        assertEquals(RecentAppsAction.STOP, AudioSettings().recentAppsAction)
        assertEquals(RecentAppsAction.STOP, RecentAppsAction.fromKey(null))
        assertEquals(RecentAppsAction.STOP, RecentAppsAction.fromKey(""))
        assertEquals(RecentAppsAction.STOP, RecentAppsAction.fromKey("unknown"))
        assertEquals(RecentAppsAction.STOP, RecentAppsAction.fromKey("stop"))
        assertEquals(RecentAppsAction.PAUSE, RecentAppsAction.fromKey("pause"))
        assertEquals(RecentAppsAction.CONTINUE, RecentAppsAction.fromKey("continue"))
    }
}
