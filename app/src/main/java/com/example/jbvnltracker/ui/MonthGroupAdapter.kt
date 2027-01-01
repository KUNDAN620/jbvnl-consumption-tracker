package com.example.jbvnltracker.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.jbvnltracker.R
import com.example.jbvnltracker.data.ConsumptionRecord
import com.example.jbvnltracker.databinding.ItemMonthGroupBinding
import com.example.jbvnltracker.util.DateSortUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MonthGroup(
    val monthKey: String,       // e.g. "2027-01"
    val monthLabel: String,     // e.g. "January 2027"
    val totalUnits: Double,
    val records: List<ConsumptionRecord>
)

/**
 * Displays rolling 90-day history grouped into collapsible Month summary cards.
 * Tapping a month card expands/collapses its full day-by-day readings.
 */
class MonthGroupAdapter(
    private val highUsageThreshold: () -> Double
) : RecyclerView.Adapter<MonthGroupAdapter.ViewHolder>() {

    private var groups: List<MonthGroup> = emptyList()
    private val expandedKeys = mutableSetOf<String>()
    private var initializedDefaultExpand = false

    fun submitGroups(newGroups: List<MonthGroup>) {
        groups = newGroups
        if (!initializedDefaultExpand && newGroups.isNotEmpty()) {
            // Keep only the current/latest month expanded by default; older months stay grouped cleanly
            expandedKeys.add(newGroups.first().monthKey)
            initializedDefaultExpand = true
        }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMonthGroupBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val group = groups[position]
        val isExpanded = expandedKeys.contains(group.monthKey)
        holder.bind(group, isExpanded, highUsageThreshold()) {
            if (expandedKeys.contains(group.monthKey)) {
                expandedKeys.remove(group.monthKey)
            } else {
                expandedKeys.add(group.monthKey)
            }
            notifyItemChanged(holder.bindingAdapterPosition)
        }
    }

    override fun getItemCount(): Int = groups.size

    class ViewHolder(private val binding: ItemMonthGroupBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private val savedTimeFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)

        fun bind(
            group: MonthGroup,
            isExpanded: Boolean,
            threshold: Double,
            onToggle: () -> Unit
        ) {
            binding.tvMonthTitle.text = group.monthLabel
            binding.tvMonthTotal.text = String.format(Locale.US, "%.2f kWh", group.totalUnits)
            binding.tvMonthMeta.text =
                "${group.records.size} day(s) • " + if (isExpanded) "Tap to collapse" else "Tap to view daily list"
            binding.tvExpandArrow.text = if (isExpanded) "▲" else "▼"

            binding.layoutMonthHeader.setOnClickListener { onToggle() }

            binding.layoutMonthDays.visibility = if (isExpanded) View.VISIBLE else View.GONE
            binding.layoutMonthDays.removeAllViews()

            if (isExpanded) {
                val inflater = LayoutInflater.from(binding.root.context)
                group.records.forEach { rec ->
                    val row = inflater.inflate(
                        R.layout.item_consumption,
                        binding.layoutMonthDays,
                        false
                    )
                    val tvDate = row.findViewById<TextView>(R.id.tvDate)
                    val tvMeta = row.findViewById<TextView>(R.id.tvMeta)
                    val tvUnits = row.findViewById<TextView>(R.id.tvUnits)

                    tvDate.text = DateSortUtil.formatDayLabel(rec.readingDate)
                    tvUnits.text = String.format(Locale.US, "%.2f kWh", rec.unitsKwh)
                    if (rec.unitsKwh > threshold) {
                        tvUnits.setTextColor(Color.parseColor("#F59E0B"))
                    } else {
                        tvUnits.setTextColor(Color.parseColor("#58A6FF"))
                    }
                    tvMeta.text = "Source: ${rec.source} • Saved ${savedTimeFmt.format(Date(rec.capturedAtMillis))}"

                    val params = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    row.layoutParams = params
                    binding.layoutMonthDays.addView(row)
                }
            }
        }
    }
}
