package org.emergencynetwork.app
import android.os.SystemClock
import android.widget.Spinner
import android.widget.EditText
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.data.IncidentRepository
import org.emergencynetwork.app.model.UrgencyLevel
import org.emergencynetwork.app.peer.MeshRuntime
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
class CompactScreensDeviceTest {
 @Test fun dropdownSavesSelectedUrgencyLocallyWithoutPublishingToMesh(){
  UiProfileFixture.ensure()
  val base=InstrumentationRegistry.getInstrumentation().targetContext
  val session=MeshRuntime.session(base);val before=session.snapshot().map{it.id}.toSet()
  val marker="TEST local urgency "+UUID.randomUUID()
  ActivityScenario.launch(MainActivity::class.java).use { scenario ->
   val end=SystemClock.elapsedRealtime()+15000;var ready=false
   while(!ready&&SystemClock.elapsedRealtime()<end){scenario.onActivity{ready=it.findViewById<Button>(R.id.btnBroadcast).isEnabled};if(!ready)SystemClock.sleep(100)}
   assertTrue(ready)
   scenario.onActivity { a ->
    val selector=a.findViewById<Spinner>(R.id.urgencySelector)
    assertEquals(4,selector.count);assertEquals(2,selector.selectedItemPosition)
    selector.setSelection(3)
    a.findViewById<EditText>(R.id.editIncidentText).setText(marker)
    a.findViewById<Button>(R.id.btnBroadcast).performClick()
   }
   val savedEnd=SystemClock.elapsedRealtime()+15000
   while(IncidentRepository.getAllIncidents().none{it.rawText==marker}&&SystemClock.elapsedRealtime()<savedEnd)SystemClock.sleep(100)
   assertEquals(UrgencyLevel.CRITICAL,IncidentRepository.getAllIncidents().single{it.rawText==marker}.urgency)
   assertEquals(before,session.snapshot().map{it.id}.toSet())
  }
 }
}
