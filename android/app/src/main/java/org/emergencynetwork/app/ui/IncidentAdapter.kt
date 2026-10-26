package org.emergencynetwork.app.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.DiffUtil
import androidx.core.graphics.toColorInt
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
        holder.textLocation.text = context.getString(R.string.location_display, item.locationDescription)

        // 2. Status Badge
        holder.textStatusBadge.text = if (item.declinedLocally) context.getString(R.string.status_declined_locally) else context.getString(when (item.status) {
            IncidentStatus.REPORTED -> R.string.status_reported
            IncidentStatus.OFFERED -> R.string.status_offered
            IncidentStatus.ACCEPTED -> R.string.status_accepted
            IncidentStatus.DECLINED -> R.string.status_declined
            IncidentStatus.EN_ROUTE -> R.string.status_en_route
            IncidentStatus.ARRIVED -> R.string.status_arrived
            IncidentStatus.RESOLVED -> R.string.status_resolved
        })
        when (item.status) {
            IncidentStatus.REPORTED -> holder.textStatusBadge.setBackgroundColor("#1E88E5".toColorInt())
            IncidentStatus.OFFERED -> holder.textStatusBadge.setBackgroundColor("#FB8C00".toColorInt())
            IncidentStatus.ACCEPTED -> holder.textStatusBadge.setBackgroundColor("#43A047".toColorInt())
            IncidentStatus.DECLINED -> holder.textStatusBadge.setBackgroundColor("#757575".toColorInt())
            IncidentStatus.EN_ROUTE -> holder.textStatusBadge.setBackgroundColor("#00897B".toColorInt())
            IncidentStatus.ARRIVED -> holder.textStatusBadge.setBackgroundColor("#2E7D32".toColorInt())
            IncidentStatus.RESOLVED -> holder.textStatusBadge.setBackgroundColor("#546E7A".toColorInt())
        }

        // 3. Urgency Badge
        holder.textUrgencyBadge.text = context.getString(when(item.urgency) {
            UrgencyLevel.LOW -> R.string.urgency_low
            UrgencyLevel.MEDIUM -> R.string.urgency_medium
            UrgencyLevel.HIGH -> R.string.urgency_high
            UrgencyLevel.CRITICAL -> R.string.urgency_critical
        })
        when (item.urgency) {
            UrgencyLevel.LOW -> holder.textUrgencyBadge.setBackgroundColor("#43A047".toColorInt())
            UrgencyLevel.MEDIUM -> holder.textUrgencyBadge.setBackgroundColor("#F57C00".toColorInt())
            UrgencyLevel.HIGH -> holder.textUrgencyBadge.setBackgroundColor("#E53935".toColorInt())
            UrgencyLevel.CRITICAL -> holder.textUrgencyBadge.setBackgroundColor("#B71C1C".toColorInt())
        }

        // 4. Transport ACK Badge (Separation of transport receipt from human consent)
        if (item.deliveryAckReceived) {
            holder.textTransportAck.text = context.getString(R.string.badge_transport_ack)
            holder.textTransportAck.setTextColor(context.getColor(R.color.badge_ack_true))
        } else {
            holder.textTransportAck.text = context.getString(R.string.badge_transport_pending)
            holder.textTransportAck.setTextColor(context.getColor(R.color.badge_ack_false))
        }

        // 5. Human Consent Badge (INV-01)
        if (item.humanConfirmedConsent) {
            holder.textHumanConsent.text = context.getString(R.string.badge_human_accepted)
            holder.textHumanConsent.setTextColor(context.getColor(R.color.badge_ack_true))
        } else {
            holder.textHumanConsent.text = context.getString(R.string.badge_human_pending)
            holder.textHumanConsent.setTextColor(context.getColor(R.color.badge_ack_false))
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
                holder.btnDeclineAction.visibility = if (item.declinedLocally) View.GONE else View.VISIBLE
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
        NetworkUi.applyReadableFont(holder.itemView)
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
        val oldItems = items
        val changes = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = oldItems.size
            override fun getNewListSize() = newItems.size
            override fun areItemsTheSame(oldPosition: Int, newPosition: Int) = oldItems[oldPosition].id == newItems[newPosition].id
            override fun areContentsTheSame(oldPosition: Int, newPosition: Int) = oldItems[oldPosition] == newItems[newPosition]
        })
        items = newItems
        changes.dispatchUpdatesTo(this)
    }
}
