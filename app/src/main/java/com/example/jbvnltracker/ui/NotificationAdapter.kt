package com.example.jbvnltracker.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.jbvnltracker.data.NotificationLog
import com.example.jbvnltracker.databinding.ItemNotificationBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotificationAdapter :
    ListAdapter<NotificationLog, NotificationAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemNotificationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemNotificationBinding) :
        RecyclerView.ViewHolder(binding.root) {

        private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

        fun bind(item: NotificationLog) {
            binding.tvNotifTitle.text = item.title
            binding.tvNotifBody.text = item.message
            binding.tvNotifTime.text = dateFmt.format(Date(item.createdAtMillis))

            val (label, colorHex) = when (item.type) {
                "ALTERED" -> "ALTERED • LOCKED" to "#F85149"
                "HIGH_USAGE" -> "HIGH USAGE" to "#F59E0B"
                "WARNING" -> "ACTION" to "#A855F7"
                else -> "DAILY SYNC" to "#2F81F7"
            }
            val color = Color.parseColor(colorHex)
            binding.tvBadge.text = label
            binding.tvBadge.setBackgroundColor(color)
            binding.viewAccentBar.setBackgroundColor(color)
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<NotificationLog>() {
        override fun areItemsTheSame(oldItem: NotificationLog, newItem: NotificationLog): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: NotificationLog, newItem: NotificationLog): Boolean {
            return oldItem == newItem
        }
    }
}
