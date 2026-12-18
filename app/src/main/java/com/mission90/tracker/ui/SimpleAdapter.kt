package com.mission90.tracker.ui

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

class SimpleAdapter<T>(
    private val layoutRes: Int,
    private val bind: (View, T) -> Unit,
    private val onClick: (T) -> Unit
) : RecyclerView.Adapter<SimpleAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    private var items: List<T> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<T>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(layoutRes, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        bind(holder.itemView, item)
        holder.itemView.setOnClickListener { onClick(item) }
    }
}
