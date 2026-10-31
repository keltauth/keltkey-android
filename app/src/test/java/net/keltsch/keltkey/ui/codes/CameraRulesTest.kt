package net.keltsch.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Camera permission states and the add routes of R2.8 (totp-codes M35, T21, §7.2). */
class CameraRulesTest {

    @Test
    fun grantedWinsOverEverythingElse() {
        for (asked in listOf(false, true)) {
            for (rationale in listOf(false, true)) {
                assertEquals(CameraPermission.GRANTED, cameraPermission(granted = true, asked = asked, showRationale = rationale))
            }
        }
    }

    @Test
    fun neverAskedIsNotGranted() {
        assertEquals(CameraPermission.NOT_GRANTED, cameraPermission(granted = false, asked = false, showRationale = false))
        assertEquals(CameraPermission.NOT_GRANTED, cameraPermission(granted = false, asked = false, showRationale = true))
    }

    @Test
    fun askedWithRationaleIsNotGranted() {
        assertEquals(CameraPermission.NOT_GRANTED, cameraPermission(granted = false, asked = true, showRationale = true))
    }

    @Test
    fun askedWithoutRationaleIsPermanentlyDenied() {
        assertEquals(CameraPermission.PERMANENTLY_DENIED, cameraPermission(granted = false, asked = true, showRationale = false))
    }

    @Test
    fun plusOpensTheCameraScreenUnlessPermanentlyDenied() {
        assertEquals(CodesScreen.CAMERA, plusTarget(CameraPermission.NOT_GRANTED))
        assertEquals(CodesScreen.CAMERA, plusTarget(CameraPermission.GRANTED))
        assertEquals(CodesScreen.TEXT, plusTarget(CameraPermission.PERMANENTLY_DENIED))
    }

    @Test
    fun useCameraInsteadAlwaysOpensTheCameraScreen() {
        for (p in CameraPermission.entries) assertEquals(CodesScreen.CAMERA, useCameraTarget(p))
    }

    @Test
    fun theCameraScreenRequestsOnEntryInEveryStateButGranted() {
        assertTrue(launchOnEntry(CameraPermission.NOT_GRANTED))
        assertFalse(launchOnEntry(CameraPermission.GRANTED))
        assertTrue(launchOnEntry(CameraPermission.PERMANENTLY_DENIED))
    }

    @Test
    fun aUserMisclassifiedAsPermanentlyDeniedStillReachesTheRequest() {
        // Rationale is also false after a dismissed first dialog: "+" goes to the text screen, but
        // Use camera instead leads to the camera screen, which still launches the request.
        val p = cameraPermission(granted = false, asked = true, showRationale = false)
        assertEquals(CodesScreen.TEXT, plusTarget(p))
        assertEquals(CodesScreen.CAMERA, useCameraTarget(p))
        assertTrue(launchOnEntry(p))
    }
}
