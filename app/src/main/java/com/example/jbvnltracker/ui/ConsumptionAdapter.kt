package com.example.jbvnltracker.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.jbvnltracker.data.ConsumptionRecord
import com.example.jbvnltracker.databinding.ItemConsumptionBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ConsumptionAdapter :
    ListAdapter<ConsumptionRecord, ConsumptionAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemConsumptionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemConsumptionBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private val timeFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
        private val outDayFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
        private val inputFormats = listOf(
            SimpleDateFormat("yyyy-MM-dd", Locale.US),
            SimpleDateFormat("dd-MM-yyyy", Locale.US),
            SimpleDateFormat("dd/MM/yyyy", Locale.US),
            SimpleDateFormat("dd-MMM-yyyy", Locale.US),
            SimpleDateFormat("dd MMM yyyy", Locale.US)
        )

        fun bind(record: ConsumptionRecord) {
            binding.tvDate.text = formatDayLabel(record.readingDate)
            binding.tvUnits.text = String.format(Locale.US, "%.2f kWh", record.unitsKwh)
            val metaParts = buildList {
                add("Source: ${record.source}")
                if (record.rawLabel.isNotBlank()) add(record.rawLabel)
                add("Saved ${timeFormat.format(Date(record.capturedAtMillis))}")
            }
            binding.tvMeta.text = metaParts.joinToString(" • ")
        }

        private fun formatDayLabel(raw: String): String {
            for (fmt in inputFormats) {
                try {
                    val parsed = fmt.parse(raw.trim())
                    if (parsed != null) return outDayFmt.format(parsed)
                } catch (_: Exception) {}
            }
            return raw
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ConsumptionRecord>() {
        override fun areItemsTheSame(oldItem: ConsumptionRecord, newItem: ConsumptionRecord): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: ConsumptionRecord, newItem: ConsumptionRecord): Boolean {
            return oldItem == newItem
        }
    }
}
