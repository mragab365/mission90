package com.mission90.tracker.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.mission90.tracker.R
import com.mission90.tracker.data.Prefs
import com.mission90.tracker.data.Repo
import com.mission90.tracker.util.Fmt
import com.mission90.tracker.widget.WidgetUpdater
import com.mission90.tracker.water.Water
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var messages: Array<String>
    private var motivationIndex = 0
    private var targetShort = "90"

    private val rotate = object : Runnable {
        override fun run() {
            showMotivation(motivationIndex + 1)
            handler.postDelayed(this, ROTATE_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Default interface language is English; the user can switch to Arabic in Settings.
        if (!Prefs.languageInitialized(this)) {
            Prefs.setLanguageInitialized(this)
            if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
            }
        }
        setContentView(R.layout.activity_main)

        messages = resources.getStringArray(R.array.motivation)
        motivationIndex = (LocalDate.now().toEpochDay() % messages.size).toInt()

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.inflateMenu(R.menu.menu_main)
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_history -> { startActivity(Intent(this, HistoryActivity::class.java)); true }
                R.id.action_extra -> { startActivity(Intent(this, ExtraReadingsActivity::class.java)); true }
                R.id.action_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); true }
                else -> false
            }
        }

        findViewById<ExtendedFloatingActionButton>(R.id.fab_add).setOnClickListener {
            startActivity(AddWeightActivity.officialIntent(this, null))
        }
        findViewById<MaterialButton>(R.id.btn_add_official).setOnClickListener {
            startActivity(AddWeightActivity.officialIntent(this, null))
        }
        findViewById<MaterialButton>(R.id.btn_add_extra).setOnClickListener {
            startActivity(AddWeightActivity.extraIntent(this, null))
        }
        findViewById<MaterialButton>(R.id.btn_all_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btn_all_extra).setOnClickListener {
            startActivity(Intent(this, ExtraReadingsActivity::class.java))
        }
        findViewById<View>(R.id.tv_water).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.motivation_box).setOnClickListener { showMotivation(motivationIndex + 1) }
    }

    override fun onResume() {
        super.onResume()
        Water.ensureScheduled(this)
        render()
        WidgetUpdater.updateAll(this)
        handler.postDelayed(rotate, ROTATE_MS)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(rotate)
    }

    private fun showMotivation(index: Int) {
        motivationIndex = ((index % messages.size) + messages.size) % messages.size
        findViewById<TextView>(R.id.tv_motivation).text =
            String.format(messages[motivationIndex], targetShort)
    }

    private fun render() {
        val s = Repo.stats(this)
        val history = Repo.history(this)
        targetShort = Fmt.kgShort(s.targetCenti)
        findViewById<TextView>(R.id.tv_app_title).text = getString(R.string.title_fmt, targetShort)

        findViewById<TextView>(R.id.tv_current).text = if (s.hasData) Fmt.kgUnit(this, s.currentCenti) else "—"
        findViewById<TextView>(R.id.tv_last_date).text =
            s.lastDate?.let { getString(R.string.last_weighin, Fmt.date(it)) } ?: getString(R.string.no_data)

        findViewById<TextView>(R.id.tv_start).text = Fmt.kgUnit(this, s.startCenti)
        findViewById<TextView>(R.id.tv_lost).text = Fmt.kgUnit(this, s.lostCenti)
        findViewById<TextView>(R.id.tv_target).text = Fmt.kgUnit(this, s.targetCenti)
        findViewById<TextView>(R.id.tv_remaining).text = Fmt.kgUnit(this, s.remainingCenti)

        findViewById<TextView>(R.id.tv_progress_label).text = getString(R.string.progress_to, Fmt.kg(s.targetCenti))
        findViewById<TextView>(R.id.tv_pct).text = Fmt.pct(s.progress)
        val pb = findViewById<ProgressBar>(R.id.pb_progress)
        pb.max = 10000
        pb.progress = Fmt.progressInt(s.progress)
        findViewById<TextView>(R.id.tv_progress_detail).text = getString(
            R.string.progress_detail,
            Fmt.kg(maxOf(0L, s.lostCenti)),
            Fmt.kg(maxOf(0L, s.requiredCenti))
        )

        val goal = findViewById<TextView>(R.id.tv_goal)
        if (s.goalReached) {
            goal.visibility = View.VISIBLE
            goal.text = getString(R.string.goal_achieved, Fmt.kg(s.targetCenti))
        } else {
            goal.visibility = View.GONE
        }

        // Official history (chronological, latest highlighted)
        val container = findViewById<LinearLayout>(R.id.history_container)
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (row in history) {
            val v = inflater.inflate(R.layout.item_history_row, container, false)
            Rows.bindHistory(v, row)
            v.setOnClickListener { startActivity(Intent(this, HistoryActivity::class.java)) }
            container.addView(v)
        }

        // Extra readings (separate, latest 3)
        val extraContainer = findViewById<LinearLayout>(R.id.extra_container)
        extraContainer.removeAllViews()
        val extras = Repo.extras(this)
        for (e in extras.take(3)) {
            val v = inflater.inflate(R.layout.item_extra_row, extraContainer, false)
            Rows.bindExtra(v, e)
            extraContainer.addView(v)
        }
        findViewById<TextView>(R.id.tv_extra_empty).visibility = if (extras.isEmpty()) View.VISIBLE else View.GONE

        val water = findViewById<TextView>(R.id.tv_water)
        water.text = if (Water.enabled(this) && Water.nextAt(this) > 0) {
            val t = Instant.ofEpochMilli(Water.nextAt(this)).atZone(ZoneId.systemDefault()).toLocalTime()
            getString(R.string.water_card_on, Water.glassesToday(this), Water.hhmm(t.hour * 60 + t.minute))
        } else {
            getString(R.string.water_card_off)
        }

        showMotivation(motivationIndex)
    }

    companion object {
        private const val ROTATE_MS = 10_000L
    }
}
