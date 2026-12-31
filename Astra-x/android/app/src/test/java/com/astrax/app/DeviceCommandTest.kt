package com.astrax.app

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceCommandTest {
    @Test fun recognizesExplicitNavigationCommands() {
        assertEquals("BACK", localDeviceAction("go back"))
        assertEquals("HOME", localDeviceAction("go home"))
        assertEquals("NOTIFICATIONS", localDeviceAction("show notifications"))
        assertEquals("QUICK_SETTINGS", localDeviceAction("open quick settings"))
    }

    @Test fun commandMatchingIsCaseInsensitiveAndTrimmed() {
        assertEquals("BACK", localDeviceAction("  GO BACK  "))
    }

    @Test fun rejectsAmbiguousOrUnsupportedCommands() {
        assertEquals(null, localDeviceAction("open messages"))
        assertEquals(null, localDeviceAction("tap the first button"))
        assertEquals(null, localDeviceAction("go home and open settings"))
    }
}
