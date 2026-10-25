package org.emergencynetwork.app.ui

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import org.emergencynetwork.app.R
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import org.emergencynetwork.app.model.UrgencyLevel

class IncidentAdapter(
    private var items: List<Incident>,
    private val onAcceptClicked: (Incident) -> Unit,
    private val onDeclineClicked: (Incident) -> Unit,
    private val onArrivedClicked: (Incident) -> Unit
) : RecyclerView.Adapter<IncidentAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val textStatusBadge: TextView = view.findViewById(R.id.textStatusBadge)
        val textUrgencyBadge: TextView = view.findViewById(R.id.textUrgencyBadge)
        val textRawMessage: TextView = view.findViewById(R.id.textRawMessage)
        val textLocation: TextView = view.findViewById(R.id.textLocation)
        val textTransportAck: TextView = view.findViewById(R.id.textTransportAck)
        val textHumanConsent: TextView = view.findViewById(R.id.textHumanConsent)
        val textArrivalProtected: TextView = view.findViewById(R.id.textArrivalProtected)
        val layoutActions: View = view.findViewById(R.id.layoutActions)
        val btnAcceptAction: Button = view.findViewById(R.id.btnAcceptAction)
        val btnDeclineAction: Button = view.findViewById(R.id.btnDeclineAction)
        val btnArrivedAction: Button = view.findViewById(R.id.btnArrivedAction)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_incident, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        // 1. Raw Message (Preserves verbatim English / Hindi / Hinglish text)
        holder.textRawMessage.text = item.rawText
        holder.textLocation.text = context.getString(R.string.location_hint) + ": " + item.locationDescription

        // 2. Status Badge
        holder.textStatusBadge.text = item.status.name
        when (item.status) {
            IncidentStatus.REPORTED -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#1E88E5"))
            IncidentStatus.OFFERED -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#FB8C00"))
            IncidentStatus.ACCEPTED -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#43A047"))
            IncidentStatus.DECLINED -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#757575"))
            IncidentStatus.EN_ROUTE -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#00897B"))
            IncidentStatus.ARRIVED -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#2E7D32"))
            IncidentStatus.RESOLVED -> holder.textStatusBadge.setBackgroundColor(Color.parseColor("#546E7A"))
        }

        // 3. Urgency Badge
        holder.textUrgencyBadge.text = item.urgency.name
        when (item.urgency) {
            UrgencyLevel.LOW -> holder.textUrgencyBadge.setBackgroundColor(Color.parseColor("#43A047"))
            UrgencyLevel.MEDIUM -> holder.textUrgencyBadge.setBackgroundColor(Color.parseColor("#F57C00"))
            UrgencyLevel.HIGH -> holder.textUrgencyBadge.setBackgroundColor(Color.parseColor("#E53935"))
            UrgencyLevel.CRITICAL -> holder.textUrgencyBadge.setBackgroundColor(Color.parseColor("#B71C1C"))
        }

        // 4. Transport ACK Badge (Separation of transport receipt from human consent)
        if (item.deliveryAckReceived) {
            holder.textTransportAck.text = context.getString(R.string.badge_transport_ack)
            holder.textTransportAck.setTextColor(Color.parseColor("#00897B"))
        } else {
            holder.textTransportAck.text = context.getString(R.string.badge_transport_pending)
            holder.textTransportAck.setTextColor(Color.parseColor("#E65100"))
        }

        // 5. Human Consent Badge (INV-01)
        if (item.humanConfirmedConsent) {
            holder.textHumanConsent.text = context.getString(R.string.badge_human_accepted)
            holder.textHumanConsent.setTextColor(Color.parseColor("#2E7D32"))
        } else {
            holder.textHumanConsent.text = context.getString(R.string.badge_human_pending)
            holder.textHumanConsent.setTextColor(Color.parseColor("#C62828"))
        }

        // 6. Arrival Protection Badge (INV-03)
        if (item.arrivalProtected || item.status == IncidentStatus.ARRIVED) {
            holder.textArrivalProtected.visibility = View.VISIBLE
        } else {
            holder.textArrivalProtected.visibility = View.GONE
        }

        // 7. Action Button Logic
        when (item.status) {
            IncidentStatus.REPORTED, IncidentStatus.OFFERED -> {
                holder.layoutActions.visibility = View.VISIBLE
                holder.btnAcceptAction.visibility = View.VISIBLE
                holder.btnDeclineAction.visibility = View.VISIBLE
                holder.btnArrivedAction.visibility = View.GONE

                holder.btnAcceptAction.setOnClickListener {
                    showAcceptConfirmationDialog(context, item)
                }
                holder.btnDeclineAction.setOnClickListener {
                    showDeclineConfirmationDialog(context, item)
                }
            }
            IncidentStatus.ACCEPTED, IncidentStatus.EN_ROUTE -> {
                holder.layoutActions.visibility = View.VISIBLE
                holder.btnAcceptAction.visibility = View.GONE
                holder.btnDeclineAction.visibility = View.GONE
                holder.btnArrivedAction.visibility = View.VISIBLE

                holder.btnArrivedAction.setOnClickListener {
                    onArrivedClicked(item)
                }
            }
            IncidentStatus.ARRIVED, IncidentStatus.RESOLVED, IncidentStatus.DECLINED -> {
                holder.layoutActions.visibility = View.GONE
            }
        }
    }

    private fun showAcceptConfirmationDialog(context: Context, item: Incident) {
        AlertDialog.Builder(context)
            .setTitle(R.string.btn_accept)
            .setMessage(R.string.confirm_accept_msg)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                onAcceptClicked(item)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showDeclineConfirmationDialog(context: Context, item: Incident) {
        AlertDialog.Builder(context)
            .setTitle(R.string.btn_decline)
            .setMessage(R.string.confirm_decline_msg)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                onDeclineClicked(item)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newItems: List<Incident>) {
        this.items = newItems
        notifyDataSetChanged()
    }
}
