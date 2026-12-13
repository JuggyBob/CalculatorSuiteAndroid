package com.calcsuite.updater

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Batch L seam tests (slice 28): 28-F9/F10 deleted dead suppression and
 * dialog-synthesis code, 28-F11 prompts for NoPackage releases, 28-F12
 * only consumes the startup attempt when eligible, 28-F14 compares the
 * current signers. Pure JVM file reads, like the i18n seam tests.
 */
class BatchLUpdaterSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun source(relative: String): String = File(sourceRoot(), relative).readText()

    @Test fun deadDialogSynthesisAndSingleTagSuppressionStayDeleted() {
        val policy = source("updater/UpdatePromptPolicy.kt")
        assertFalse(policy.contains("fun dialogStateFor"))
        assertFalse(policy.contains("data class CachedCandidate"))
        assertFalse(policy.contains("fun suppressionAfterNeverShow"))
        val cache = source("updater/ReleaseCache.kt")
        assertFalse(cache.contains("suspend fun suppress(tag"))
    }

    @Test fun aboutDialogHasNoNeverShowAgainButton() {
        val ui = source("ui/update/UpdateUi.kt")
        assertFalse(ui.contains("update_never_show_again"))
        assertFalse(ui.contains("onNeverShowAgain:"))
    }

    @Test fun noPackageReleasesReachTheStartupPrompt() {
        val gate = source("ui/update/UpdateGate.kt")
        assertTrue(gate.contains("is UpdateUiState.NoPackage"))
        assertTrue(gate.contains("onOpenReleasePage"))
        val ui = source("ui/update/UpdateUi.kt")
        assertTrue(ui.contains("canInstall"))
    }

    @Test fun startupAttemptIsMarkedOnlyWhenEligible() {
        val vm = source("ui/update/UpdateViewModel.kt")
        val eligibleReturn = vm.indexOf("if (!eligible) return false")
        val marked = vm.indexOf("startupCheckDone = true", vm.indexOf("fun beginStartupCheck"))
        assertTrue(eligibleReturn >= 0 && marked > eligibleReturn)
        val gate = source("ui/update/UpdateGate.kt")
        assertTrue(gate.contains("registerDefaultNetworkCallback"))
        assertTrue(gate.contains("onlineNow"))
    }

    @Test fun signatureCheckUsesCurrentSignersOnly() {
        val installer = source("updater/ApkInstaller.kt")
        assertTrue(installer.contains("apkContentsSigners"))
        assertFalse(installer.contains("signingCertificateHistory.map"))
    }
}
