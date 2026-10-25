package org.emergencynetwork.app

import android.os.SystemClock
import android.widget.TextView
import android.widget.EditText
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.graphics.ColorUtils
import org.emergencynetwork.app.data.IncidentRepository
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import org.emergencynetwork.app.model.UrgencyLevel
import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.nativecore.NativeIncidentPersistence
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class IntegratedAppTest {
    @org.junit.Before fun setUpProfile(){UiProfileFixture.ensure()}
    @Test fun darkModeKeepsIncidentInputReadable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES) }
                val deadline = SystemClock.elapsedRealtime() + 15_000
                var readable = false
                while (!readable && SystemClock.elapsedRealtime() < deadline) {
                    scenario.onActivity { activity ->
                        val background = activity.getColor(R.color.card_background)
                        val foreground = activity.findViewById<EditText>(R.id.editIncidentText).currentTextColor
                        val night = activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
                        readable = night && ColorUtils.calculateContrast(foreground, background) >= 4.5
                    }
                    if (!readable) SystemClock.sleep(100)
                }
                assertTrue("Dark mode input lost contrast", readable)
            } finally {
                instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) }
            }
        }
    }
    @Test fun hindiInterfaceUsesLocalizedResources() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("hi")) }
                val deadline = SystemClock.elapsedRealtime() + 15_000
                var translated = false
                while (!translated && SystemClock.elapsedRealtime() < deadline) {
                    scenario.onActivity { translated = it.getString(R.string.app_name) == "आपातकालीन नेटवर्क" }
                    if (!translated) SystemClock.sleep(100)
                }
                assertTrue("Hindi interface resources did not load", translated)
            } finally {
                instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
            }
        }
    }
    @Test fun actualAndroidJniExecutesDomainMatchingStorageAndFraming() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val result = NativeCore.selfTest(context.filesDir)
        for (key in listOf("domain", "matching", "storage", "transport")) assertTrue(key, result.getBoolean(key))
        assertFalse(result.getBoolean("radioConnected"))
    }

    @Test fun acceptedArrivalPersistsThroughRealNativeJournal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "native-test-${UUID.randomUUID()}")
        assertTrue(directory.mkdir())
        val storage = NativeIncidentPersistence(directory)
        IncidentRepository.initialize(storage, "test-local-id")
        val raw = "  मदद चाहिए, boat nahi hai  "
        val item = Incident(rawText = raw, locationDescription = "Unknown", urgency = UrgencyLevel.HIGH)
        NativeCore.analyze(raw, directory)
        IncidentRepository.addIncident(item)
        IncidentRepository.acceptIncident(item.id)
        IncidentRepository.reportArrived(item.id)
        IncidentRepository.initialize(NativeIncidentPersistence(directory), "test-local-id")
        val restored = IncidentRepository.getAllIncidents().single()
        assertEquals(raw, restored.rawText)
        assertEquals(IncidentStatus.ARRIVED, restored.status)
        assertTrue(restored.humanConfirmedConsent && restored.arrivalProtected)
        assertFalse(restored.deliveryAckReceived)
        assertTrue(File(directory, "incidents.journal").delete())
        assertTrue(directory.delete())
    }

    @Test fun interfaceStartsWithNativeEngineAndSurvivesRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun awaitReady() {
                val deadline = SystemClock.elapsedRealtime() + 15_000
                var ready = false
                while (!ready && SystemClock.elapsedRealtime() < deadline) {
                    scenario.onActivity { activity ->
                        ready = activity.findViewById<TextView>(R.id.textEngineStatus).text.toString() == activity.getString(R.string.engine_ready)
                    }
                    if (!ready) SystemClock.sleep(100)
                }
                assertTrue("Real native engine failed to initialize in the interface", ready)
            }
            awaitReady()
            val raw = "UI check: मदद चाहिए, boat nahi hai ${UUID.randomUUID()}"
            scenario.onActivity { activity ->
                activity.findViewById<EditText>(R.id.editIncidentText).setText(raw)
                activity.findViewById<EditText>(R.id.editLocation).setText("Synthetic test location")
                activity.findViewById<Button>(R.id.btnBroadcast).performClick()
            }
            val savedDeadline = SystemClock.elapsedRealtime() + 15_000
            while (IncidentRepository.getAllIncidents().none { it.rawText == raw } && SystemClock.elapsedRealtime() < savedDeadline) {
                SystemClock.sleep(100)
            }
            assertTrue("UI action did not persist the submitted text", IncidentRepository.getAllIncidents().any { it.rawText == raw && !it.deliveryAckReceived })
            scenario.recreate()
            awaitReady()
            assertTrue("Incident disappeared after Activity recreation", IncidentRepository.getAllIncidents().any { it.rawText == raw })
        }
    }
}
