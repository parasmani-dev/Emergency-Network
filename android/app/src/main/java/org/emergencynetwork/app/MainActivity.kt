package org.emergencynetwork.app

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import org.emergencynetwork.app.data.IncidentRepository
import org.emergencynetwork.app.databinding.ActivityMainBinding
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.UrgencyLevel
import org.emergencynetwork.app.ui.IncidentAdapter

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: IncidentAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupBroadcastButton()
        refreshIncidentList()
    }

    private fun setupRecyclerView() {
        adapter = IncidentAdapter(
            items = IncidentRepository.getAllIncidents(),
            onAcceptClicked = { incident ->
                IncidentRepository.acceptIncident(incident.id)
                refreshIncidentList()
                Toast.makeText(
                    this,
                    "Accepted incident: Conscious human consent recorded (INV-01)",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDeclineClicked = { incident ->
                IncidentRepository.declineIncident(incident.id)
                refreshIncidentList()
                Toast.makeText(
                    this,
                    "Declined incident: Incident remains open in mesh for reoffer",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onArrivedClicked = { incident ->
                IncidentRepository.reportArrived(incident.id)
                refreshIncidentList()
                Toast.makeText(
                    this,
                    "Arrival reported: Protected arrival active (INV-03)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )

        binding.recyclerIncidents.layoutManager = LinearLayoutManager(this)
        binding.recyclerIncidents.adapter = adapter
    }

    private fun setupBroadcastButton() {
        binding.btnBroadcast.setOnClickListener {
            val rawText = binding.editIncidentText.text?.toString()?.trim().orEmpty()
            val location = binding.editLocation.text?.toString()?.trim().orEmpty()

            if (rawText.isEmpty()) {
                Toast.makeText(this, "Please describe the emergency incident", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val urgency = when (binding.radioGroupUrgency.checkedRadioButtonId) {
                R.id.radioLow -> UrgencyLevel.LOW
                R.id.radioMedium -> UrgencyLevel.MEDIUM
                R.id.radioHigh -> UrgencyLevel.HIGH
                R.id.radioCritical -> UrgencyLevel.CRITICAL
                else -> UrgencyLevel.HIGH
            }

            val locationText = if (location.isNotEmpty()) location else "Local vicinity (~100m)"

            val newIncident = Incident(
                rawText = rawText,
                locationDescription = locationText,
                urgency = urgency,
                deliveryAckReceived = true, // Transport simulated ACK
                humanConfirmedConsent = false // No human volunteer has accepted yet
            )

            IncidentRepository.addIncident(newIncident)

            // Clear inputs
            binding.editIncidentText.setText("")
            binding.editLocation.setText("")
            refreshIncidentList()

            Toast.makeText(this, "Emergency broadcasted locally to mesh", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshIncidentList() {
        val list = IncidentRepository.getAllIncidents()
        adapter.updateList(list)

        if (list.isEmpty()) {
            binding.textEmptyList.visibility = android.view.View.VISIBLE
        } else {
            binding.textEmptyList.visibility = android.view.View.GONE
        }
    }
}
