package org.emergencynetwork.app

import org.emergencynetwork.app.peer.PeerActivity
import android.view.View
import android.view.ViewGroup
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
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))}else emptyList()
    @Test fun hubHasThreeTabsAndNoLocalOnlyOrQrEntry() {
        ActivityScenario.launch(PeerActivity::class.java).use{scenario->scenario.onActivity{a->val buttons=all(a.window.decorView).filterIsInstance<Button>().map{it.text.toString()};assertTrue(buttons.containsAll(listOf("Hub","Hazards","Command")));assertFalse(buttons.any{it.contains("Local only")||it.contains("QR")});assertThrows(android.content.pm.PackageManager.NameNotFoundException::class.java){a.packageManager.getActivityInfo(android.content.ComponentName(a.packageName,"org.emergencynetwork.app.MainActivity"),0)}}}
    }
    @Test fun systemDarkModeKeepsSingleLightPaletteReadable() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(PeerActivity::class.java).use{scenario->try{instrumentation.runOnMainSync{AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)};val end=SystemClock.elapsedRealtime()+15000;var readable=false;while(!readable&&SystemClock.elapsedRealtime()<end){scenario.onActivity{a->assertEquals(android.graphics.Color.parseColor("#FAF4E9"),a.getColor(R.color.surface));assertEquals(android.graphics.Color.parseColor("#282B29"),a.getColor(R.color.on_surface));assertTrue(a.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0);readable=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString()=="Your community, connected"&&ColorUtils.calculateContrast(it.currentTextColor,a.getColor(R.color.surface))>=4.5}};if(!readable)SystemClock.sleep(100)};assertTrue(readable)}finally{instrumentation.runOnMainSync{AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)}}}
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

}
