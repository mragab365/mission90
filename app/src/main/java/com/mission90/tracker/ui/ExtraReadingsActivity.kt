package com.mission90.tracker.ui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.mission90.tracker.R
import com.mission90.tracker.data.ExtraEntry
import com.mission90.tracker.data.Repo
import com.mission90.tracker.util.Fmt

class ExtraReadingsActivity : AppCompatActivity() {

    private lateinit var adapter: SimpleAdapter<ExtraEntry>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.title = getString(R.string.menu_extra)
        toolbar.setNavigationOnClickListener { finish() }

        val banner = findViewById<TextView>(R.id.tv_banner)
        banner.text = getString(R.string.extra_note)
        banner.visibility = View.VISIBLE

        adapter = SimpleAdapter(R.layout.item_extra_row, { v, e -> Rows.bindExtra(v, e) }) { e -> onRow(e) }
        val rv = findViewById<RecyclerView>(R.id.recycler)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        val fab = findViewById<ExtendedFloatingActionButton>(R.id.fab)
        fab.text = getString(R.string.add_extra)
        fab.setOnClickListener { startActivity(AddWeightActivity.extraIntent(this, null)) }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        val list = Repo.extras(this)
        adapter.submit(list)
        val empty = findViewById<TextView>(R.id.tv_empty)
        empty.text = getString(R.string.no_extra)
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun onRow(e: ExtraEntry) {
        val title = Fmt.kgUnit(this, e.weightCenti) + " · " + Fmt.date(e.date)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(arrayOf(getString(R.string.edit), getString(R.string.delete))) { _, which ->
                if (which == 0) {
                    startActivity(AddWeightActivity.extraIntent(this, e.id))
                } else {
                    AlertDialog.Builder(this)
                        .setTitle(R.string.delete_confirm)
                        .setMessage(title)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete) { _, _ ->
                            Repo.deleteExtra(this, e.id)
                            Toast.makeText(this, R.string.deleted, Toast.LENGTH_SHORT).show()
                            load()
                        }
                        .show()
                }
            }
            .show()
    }
}
