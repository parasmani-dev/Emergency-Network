package org.emergencynetwork.app

import android.os.Bundle
import android.widget.Toast
import org.emergencynetwork.app.profile.LocalAccessActivity
import androidx.recyclerview.widget.LinearLayoutManager
import org.emergencynetwork.app.data.IncidentRepository
import org.emergencynetwork.app.databinding.ActivityMainBinding
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.UrgencyLevel
import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.nativecore.NativeIncidentPersistence
import org.emergencynetwork.app.ui.IncidentAdapter
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : LocalAccessActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: IncidentAdapter
    private val worker = Executors.newSingleThreadExecutor()
    private var ready = false
    private var busy = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        binding = ActivityMainBinding.inflate(layoutInflater)
        binding.toolbar.visibility=android.view.View.GONE
        org.emergencynetwork.app.ui.NetworkUi.shell(this,
            org.emergencynetwork.app.ui.NetworkUi.words(this,"Local notebook","स्थानीय नोटबुक"),
            org.emergencynetwork.app.ui.NetworkUi.words(this,"On this phone only • Never shared over Bluetooth","केवल इस फ़ोन पर • ब्लूटूथ से साझा नहीं"),2,binding.root)
        org.emergencynetwork.app.ui.NetworkUi.applyReadableFont(binding.root)
        adapter = IncidentAdapter(emptyList(),
            onAcceptClicked = { item -> perform(R.string.accept_recorded) { IncidentRepository.acceptIncident(item.id) } },
            onDeclineClicked = { item -> perform(R.string.decline_recorded) { IncidentRepository.declineIncident(item.id) } },
            onArrivedClicked = { item -> perform(R.string.arrival_recorded) { IncidentRepository.reportArrived(item.id) } })
        binding.recyclerIncidents.layoutManager = LinearLayoutManager(this)
        binding.recyclerIncidents.adapter = adapter
        binding.urgencySelector.adapter = org.emergencynetwork.app.ui.NetworkUi.spinnerAdapter(this,
            listOf(R.string.urgency_low, R.string.urgency_medium, R.string.urgency_high, R.string.urgency_critical).map { getString(it) })
        binding.urgencySelector.setSelection(state?.getInt("urgencySelection", 2) ?: 2)
        binding.btnBroadcast.isEnabled = false
        binding.btnBroadcast.setOnClickListener { saveIncident() }
        worker.execute {
            try {
                val checks = NativeCore.selfTest(filesDir)
                check(listOf("domain", "matching", "transport", "storage").all { checks.getBoolean(it) })
                val preferences = getSharedPreferences("local_identity", MODE_PRIVATE)
                val key = preferences.getString("responder", null) ?: UUID.randomUUID().toString().also {
                    check(preferences.edit().putString("responder", it).commit())
                }
                IncidentRepository.initialize(NativeIncidentPersistence(filesDir), key)
                runOnUiThread {
                    if (!isDestroyed) {
                        ready = true
                        binding.btnBroadcast.isEnabled = true
                        binding.textEngineStatus.setText(R.string.engine_ready)
                        refresh()
                    }
                }
            } catch (_: Exception) { showStartupFailure() }
              catch (_: LinkageError) { showStartupFailure() }
        }
    }

    private fun showStartupFailure() = runOnUiThread {
        if (!isDestroyed) {
            binding.textEngineStatus.setText(R.string.engine_failed)
            binding.btnBroadcast.isEnabled = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("urgencySelection", binding.urgencySelector.selectedItemPosition)
        super.onSaveInstanceState(outState)
    }
    private fun saveIncident() {
        // Preserve original Unicode text; only use isBlank for the validation check.
        val raw = binding.editIncidentText.text?.toString().orEmpty()
        val location = binding.editLocation.text?.toString().orEmpty()
        if (raw.isBlank() || raw.codePointCount(0, raw.length) > 500 ||
            location.codePointCount(0, location.length) > 256) {
            Toast.makeText(this, R.string.invalid_input, Toast.LENGTH_LONG).show()
            return
        }
        val urgency = listOf(UrgencyLevel.LOW, UrgencyLevel.MEDIUM, UrgencyLevel.HIGH, UrgencyLevel.CRITICAL)[binding.urgencySelector.selectedItemPosition]
        val incident = Incident(rawText = raw,
            locationDescription = location.ifBlank { getString(R.string.location_unknown) }, urgency = urgency)
        perform(R.string.incident_saved, clearInputs = true) {
            NativeCore.analyze(raw, filesDir)
            IncidentRepository.addIncident(incident)
        }
    }

    private fun perform(message: Int, clearInputs: Boolean = false, action: () -> Unit) {
        if (!ready || busy) return
        busy = true
        binding.btnBroadcast.isEnabled = false
        worker.execute {
            val succeeded = try { action(); true } catch (_: Exception) { false }
            runOnUiThread {
                if (!isDestroyed) {
                    busy = false
                    binding.btnBroadcast.isEnabled = ready
                    if (succeeded && clearInputs) {
                        binding.editIncidentText.setText("")
                        binding.editLocation.setText("")
                    }
                    refresh()
                    Toast.makeText(this, if (succeeded) message else R.string.action_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun refresh() {
        val items = IncidentRepository.getAllIncidents()
        adapter.updateList(items)
        binding.textEmptyList.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}