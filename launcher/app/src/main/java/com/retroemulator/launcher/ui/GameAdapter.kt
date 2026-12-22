package com.retroemulator.launcher.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.retroemulator.launcher.R
import com.retroemulator.launcher.model.GameEntry

class GameAdapter(context: Context) : BaseAdapter() {

    private val inflater = LayoutInflater.from(context)
    private var items: List<GameEntry> = emptyList()
    private var selectedPosition: Int = -1

    fun submitList(newItems: List<GameEntry>, selected: Int = if (newItems.isNotEmpty()) 0 else -1) {
        items = newItems
        selectedPosition = selected
        notifyDataSetChanged()
    }

    fun setSelectedPosition(position: Int) {
        if (selectedPosition != position) {
            selectedPosition = position
            notifyDataSetChanged()
        }
    }

    override fun getCount(): Int = items.size

    override fun getItem(position: Int): GameEntry = items[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view: View
        val holder: ViewHolder
        if (convertView == null) {
            view = inflater.inflate(R.layout.item_game, parent, false)
            holder = ViewHolder(
                badge = view.findViewById(R.id.txtSystemBadge),
                title = view.findViewById(R.id.txtGameTitle),
                source = view.findViewById(R.id.txtSourceTag)
            )
            view.tag = holder
        } else {
            view = convertView
            holder = view.tag as ViewHolder
        }

        val entry = items[position]
        holder.badge.text = entry.system.shortLabel
        holder.badge.setTextColor(entry.system.badgeColor)
        holder.title.text = entry.title
        holder.source.text = if (entry.isExternalUsb) "USB" else "INT"

        val isSelected = position == selectedPosition
        view.isActivated = isSelected
        view.isSelected = isSelected

        return view
    }

    private class ViewHolder(
        val badge: TextView,
        val title: TextView,
        val source: TextView
    )
}
