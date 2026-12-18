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
import com.mission90.tracker.data.HistoryRow
import com.mission90.tracker.data.Repo
import com.mission90.tracker.util.Fmt
import com.mission90.tracker.widget.WidgetUpdater

class HistoryActivity : AppCompatActivity() {

    private lateinit var adapter: SimpleAdapter<HistoryRow>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.title = getString(R.string.menu_history)
        toolbar.setNavigationOnClickListener { finish() }

        findViewById<View>(R.id.history_header).visibility = View.VISIBLE

        adapter = SimpleAdapter(R.layout.item_history_row, { v, row -> Rows.bindHistory(v, row) }) { row -> onRow(row) }
        val rv = findViewById<RecyclerView>(R.id.recycler)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        val fab = findViewById<ExtendedFloatingActionButton>(R.id.fab)
        fab.text = getString(R.string.add_official)
        fab.setOnClickListener { startActivity(AddWeightActivity.officialIntent(this, null)) }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        val rows = Repo.history(this)
        adapter.submit(rows)
        val empty = findViewById<TextView>(R.id.tv_empty)
        empty.text = getString(R.string.no_data)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun onRow(row: HistoryRow) {
        val title = Fmt.kgUnit(this, row.entry.weightCenti) + " · " + Fmt.date(row.entry.date)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(arrayOf(getString(R.string.edit), getString(R.string.delete))) { _, which ->
                if (which == 0) {
                    startActivity(AddWeightActivity.officialIntent(this, row.entry.id))
                } else {
                    AlertDialog.Builder(this)
                        .setTitle(R.string.delete_confirm)
                        .setMessage(title)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.delete) { _, _ ->
                            Repo.deleteOfficial(this, row.entry.id)
                            WidgetUpdater.updateAll(this)
                            Toast.makeText(this, R.string.deleted, Toast.LENGTH_SHORT).show()
                            load()
                        }
                        .show()
                }
            }
            .show()
    }
}
