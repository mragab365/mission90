package com.mission90.tracker.ui

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.os.Bundle
import android.widget.RadioGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.mission90.tracker.R
import com.mission90.tracker.data.Backup
import com.mission90.tracker.data.Prefs
import com.mission90.tracker.data.Repo
import com.mission90.tracker.util.Fmt
import com.mission90.tracker.util.LauncherName
import com.mission90.tracker.water.Water
import com.mission90.tracker.widget.WidgetUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SettingsActivity : AppCompatActivity() {

    private lateinit var etTarget: TextInputEditText
    private lateinit var tilTarget: TextInputLayout

    private val exportJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeText(uri, Backup.toJson(this))
    }
    private val exportCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) writeText(uri, Backup.toCsv(this))
    }
    private val importJson = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) doImport(uri)
    }

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, R.string.water_need_notif, Toast.LENGTH_LONG).show()
    }

    private val chipMinutes = mapOf(
        R.id.chip_5 to 5, R.id.chip_10 to 10, R.id.chip_15 to 15, R.id.chip_20 to 20,
        R.id.chip_30 to 30, R.id.chip_40 to 40, R.id.chip_60 to 60
    )
    private var updatingChips = false
    private val repeatChips = mapOf(R.id.chip_rep_5 to 5, R.id.chip_rep_10 to 10, R.id.chip_rep_15 to 15)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

        setupWater()

        tilTarget = findViewById(R.id.til_target)
        etTarget = findViewById(R.id.et_target)
        etTarget.setText(Fmt.kg(Prefs.targetCenti(this)))
        findViewById<MaterialButton>(R.id.btn_save_target).setOnClickListener { saveTarget() }

        // Widget appearance
        val rgTheme = findViewById<RadioGroup>(R.id.rg_theme)
        rgTheme.check(
            when (Prefs.widgetTheme(this)) {
                "charcoal" -> R.id.rb_theme_charcoal
                "black" -> R.id.rb_theme_black
                else -> R.id.rb_theme_green
            }
        )
        rgTheme.setOnCheckedChangeListener { _, id ->
            Prefs.setWidgetTheme(
                this,
                when (id) {
                    R.id.rb_theme_charcoal -> "charcoal"
                    R.id.rb_theme_black -> "black"
                    else -> "green"
                }
            )
            WidgetUpdater.updateAll(this)
            Toast.makeText(this, R.string.widget_theme_saved, Toast.LENGTH_SHORT).show()
        }

        // Widget content
        val widgetSwitches = mapOf(
            "header" to R.id.sw_w_header, "current" to R.id.sw_w_current, "lost" to R.id.sw_w_lost,
            "remaining" to R.id.sw_w_remaining, "bar" to R.id.sw_w_bar, "motivation" to R.id.sw_w_motivation,
            "lastDate" to R.id.sw_w_lastDate, "startTarget" to R.id.sw_w_startTarget, "history" to R.id.sw_w_history
        )
        for ((key, id) in widgetSwitches) {
            val sw = findViewById<MaterialSwitch>(id)
            sw.isChecked = Prefs.widgetFlag(this, key)
            sw.setOnCheckedChangeListener { _, on ->
                Prefs.setWidgetFlag(this, key, on)
                WidgetUpdater.updateAll(this)
            }
        }

        // Widget language
        val rgWLang = findViewById<RadioGroup>(R.id.rg_wlang)
        rgWLang.check(
            when (Prefs.widgetLang(this)) {
                "en" -> R.id.rb_wlang_en
                "ar" -> R.id.rb_wlang_ar
                else -> R.id.rb_wlang_app
            }
        )
        rgWLang.setOnCheckedChangeListener { _, id ->
            Prefs.setWidgetLang(
                this,
                when (id) {
                    R.id.rb_wlang_en -> "en"
                    R.id.rb_wlang_ar -> "ar"
                    else -> "app"
                }
            )
            WidgetUpdater.updateAll(this)
        }

        // Voice input language
        val rgVLang = findViewById<RadioGroup>(R.id.rg_vlang)
        rgVLang.check(
            when (Prefs.voiceLang(this)) {
                "ar" -> R.id.rb_vlang_ar
                "en" -> R.id.rb_vlang_en
                "phone" -> R.id.rb_vlang_phone
                else -> R.id.rb_vlang_both
            }
        )
        rgVLang.setOnCheckedChangeListener { _, id ->
            Prefs.setVoiceLang(
                this,
                when (id) {
                    R.id.rb_vlang_ar -> "ar"
                    R.id.rb_vlang_en -> "en"
                    R.id.rb_vlang_phone -> "phone"
                    else -> "both"
                }
            )
        }

        // Motivation language (widget)
        val rgMLang = findViewById<RadioGroup>(R.id.rg_mlang)
        rgMLang.check(
            when (Prefs.motivLang(this)) {
                "en" -> R.id.rb_mlang_en
                "ar" -> R.id.rb_mlang_ar
                else -> R.id.rb_mlang_widget
            }
        )
        rgMLang.setOnCheckedChangeListener { _, id ->
            Prefs.setMotivLang(
                this,
                when (id) {
                    R.id.rb_mlang_en -> "en"
                    R.id.rb_mlang_ar -> "ar"
                    else -> "widget"
                }
            )
            WidgetUpdater.updateAll(this)
        }

        // Language
        val rgLang = findViewById<RadioGroup>(R.id.rg_lang)
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        rgLang.check(
            when {
                tags.startsWith("ar") -> R.id.rb_lang_ar
                tags.startsWith("en") -> R.id.rb_lang_en
                else -> R.id.rb_lang_system
            }
        )
        rgLang.setOnCheckedChangeListener { _, id ->
            val list = when (id) {
                R.id.rb_lang_ar -> LocaleListCompat.forLanguageTags("ar")
                R.id.rb_lang_en -> LocaleListCompat.forLanguageTags("en")
                else -> LocaleListCompat.getEmptyLocaleList()
            }
            AppCompatDelegate.setApplicationLocales(list)
        }

        // Backup
        findViewById<MaterialButton>(R.id.btn_export_json).setOnClickListener {
            exportJson.launch("mission90-backup-${LocalDate.now()}.json")
        }
        findViewById<MaterialButton>(R.id.btn_export_csv).setOnClickListener {
            exportCsv.launch("mission90-history-${LocalDate.now()}.csv")
        }
        findViewById<MaterialButton>(R.id.btn_import_json).setOnClickListener {
            importJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
        }

        // Reset
        findViewById<MaterialButton>(R.id.btn_reset).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.reset_confirm_title)
                .setMessage(R.string.reset_confirm_msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.reset_button) { _, _ ->
                    Repo.resetToInitial(this)
                    WidgetUpdater.updateAll(this)
                    etTarget.setText(Fmt.kg(Prefs.targetCenti(this)))
                offerRename(Prefs.targetCenti(this))
                    Toast.makeText(this, R.string.reset_done, Toast.LENGTH_SHORT).show()
                }
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshWater()
    }

    // ---------------- Water reminder ----------------

    private fun setupWater() {
        val sw = findViewById<MaterialSwitch>(R.id.sw_water)
        sw.isChecked = Water.enabled(this)
        sw.setOnCheckedChangeListener { _, on ->
            Water.setEnabled(this, on)
            if (on) askWaterPermissions()
            Water.schedule(this)
            refreshWater()
        }

        val cg = findViewById<ChipGroup>(R.id.cg_water)
        cg.setOnCheckedStateChangeListener { _, ids ->
            if (updatingChips) return@setOnCheckedStateChangeListener
            val m = ids.firstOrNull()?.let { chipMinutes[it] } ?: return@setOnCheckedStateChangeListener
            Water.setInterval(this, m)
            Water.schedule(this)
            refreshWater()
        }

        findViewById<MaterialButton>(R.id.btn_water_custom).setOnClickListener { askCustomMinutes() }

        findViewById<MaterialButton>(R.id.btn_water_from).setOnClickListener {
            pickTime(Water.startMin(this)) { Water.setStartMin(this, it) }
        }
        findViewById<MaterialButton>(R.id.btn_water_to).setOnClickListener {
            pickTime(Water.endMin(this)) { Water.setEndMin(this, it) }
        }

        val rgKeep = findViewById<RadioGroup>(R.id.rg_keep)
        rgKeep.check(
            when (Water.keepMode(this)) {
                "max" -> R.id.rb_keep_max
                "off" -> R.id.rb_keep_off
                else -> R.id.rb_keep_saver
            }
        )
        rgKeep.setOnCheckedChangeListener { _, id ->
            Water.setKeepMode(
                this,
                when (id) {
                    R.id.rb_keep_max -> "max"
                    R.id.rb_keep_off -> "off"
                    else -> "saver"
                }
            )
            Water.syncService(this)
        }

        val swVoice = findViewById<MaterialSwitch>(R.id.sw_water_voice)
        swVoice.isChecked = Water.voice(this)
        swVoice.setOnCheckedChangeListener { _, on -> Water.setVoice(this, on) }

        val cgRepeat = findViewById<ChipGroup>(R.id.cg_repeat)
        cgRepeat.setOnCheckedStateChangeListener { _, ids ->
            if (updatingChips) return@setOnCheckedStateChangeListener
            val sec = ids.firstOrNull()?.let { repeatChips[it] } ?: return@setOnCheckedStateChangeListener
            Water.setRepeatSec(this, sec)
            refreshWater()
        }
        findViewById<MaterialButton>(R.id.btn_repeat_custom).setOnClickListener { askCustomSeconds() }

        findViewById<MaterialButton>(R.id.btn_water_bg).setOnClickListener { openVivoBackgroundSettings() }
        findViewById<MaterialButton>(R.id.btn_log_clear).setOnClickListener {
            Water.clearLog(this)
            refreshWater()
        }

        findViewById<MaterialButton>(R.id.btn_water_test).setOnClickListener {
            askWaterPermissions()
            Water.show(this)
        }
    }

    private fun refreshWater() {
        val minutes = Water.interval(this)
        updatingChips = true
        val cg = findViewById<ChipGroup>(R.id.cg_water)
        val chipId = chipMinutes.entries.firstOrNull { it.value == minutes }?.key
        if (chipId != null) cg.check(chipId) else cg.clearCheck()
        val sec = Water.repeatSec(this)
        val repId = repeatChips.entries.firstOrNull { it.value == sec }?.key
        val cgRep = findViewById<ChipGroup>(R.id.cg_repeat)
        if (repId != null) cgRep.check(repId) else cgRep.clearCheck()
        updatingChips = false
        findViewById<MaterialButton>(R.id.btn_repeat_custom).text =
            if (repId == null) getString(R.string.water_repeat_custom_now, sec) else getString(R.string.water_repeat_custom)
        findViewById<TextView>(R.id.tv_water_health).text = healthText()
        val log = Water.logText(this)
        findViewById<TextView>(R.id.tv_water_log).text = if (log.isBlank()) getString(R.string.water_log_empty) else log

        findViewById<MaterialButton>(R.id.btn_water_custom).text =
            if (chipId == null) getString(R.string.water_custom_now, minutes) else getString(R.string.water_custom)
        findViewById<MaterialButton>(R.id.btn_water_from).text =
            getString(R.string.water_from, Water.hhmm(Water.startMin(this)))
        findViewById<MaterialButton>(R.id.btn_water_to).text =
            getString(R.string.water_to, Water.hhmm(Water.endMin(this)))

        val next = Water.nextAt(this)
        findViewById<TextView>(R.id.tv_water_next).text = if (Water.enabled(this) && next > 0) {
            val t = Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDateTime()
            val day = if (t.toLocalDate() == LocalDate.now()) "" else " (" + Fmt.date(t.toLocalDate()) + ")"
            getString(R.string.water_next, Water.hhmm(t.hour * 60 + t.minute) + day)
        } else {
            getString(R.string.water_off)
        }
        findViewById<TextView>(R.id.tv_water_today).text = getString(R.string.water_today, Water.glassesToday(this))
    }

    private fun pickTime(current: Int, save: (Int) -> Unit) {
        TimePickerDialog(this, { _, h, m ->
            save(h * 60 + m)
            Water.schedule(this)
            refreshWater()
        }, current / 60, current % 60, true).show()
    }

    private fun askCustomMinutes() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.setText(Water.interval(this).toString())
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(input)
        AlertDialog.Builder(this)
            .setTitle(R.string.water_custom_title)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val v = Fmt.normalizeDigits(input.text.toString()).trim().toIntOrNull()
                if (v == null || v < 1 || v > 240) {
                    Toast.makeText(this, R.string.water_bad_minutes, Toast.LENGTH_LONG).show()
                } else {
                    Water.setInterval(this, v)
                    Water.schedule(this)
                    refreshWater()
                }
            }
            .show()
    }

    /** What can stop reminders on this phone, with ✅ / ❌. */
    private fun healthText(): String {
        val ok = "✅"
        val bad = "❌"
        val notif = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val pm = getSystemService(PowerManager::class.java)
        val battery = pm?.isIgnoringBatteryOptimizations(packageName) == true
        val am = getSystemService(android.app.ActivityManager::class.java)
        val notRestricted = am?.isBackgroundRestricted != true
        val alarm = getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || alarm?.canScheduleExactAlarms() == true
        return listOf(
            (if (notif) ok else bad) + " " + getString(R.string.health_notif),
            (if (battery) ok else bad) + " " + getString(R.string.health_battery),
            (if (notRestricted) ok else bad) + " " + getString(R.string.health_restricted),
            (if (exact) ok else bad) + " " + getString(R.string.health_exact),
            "⚠️ " + getString(R.string.health_vivo)
        ).joinToString("\n")
    }

    private fun askCustomSeconds() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.setText(Water.repeatSec(this).toString())
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this)
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(input)
        AlertDialog.Builder(this)
            .setTitle(R.string.water_repeat_title)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val v = Fmt.normalizeDigits(input.text.toString()).trim().toIntOrNull()
                if (v == null || v < 3 || v > 120) {
                    Toast.makeText(this, R.string.water_bad_seconds, Toast.LENGTH_LONG).show()
                } else {
                    Water.setRepeatSec(this, v)
                    refreshWater()
                }
            }
            .show()
    }

    /** Opens vivo's Autostart / background pages; falls back to the app's Android settings page. */
    private fun openVivoBackgroundSettings() {
        val pkg = packageName
        val tries = listOf(
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")),
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity")),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        )
        for (i in tries) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
            }
        }
    }

    private fun askWaterPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            } catch (e: Exception) {
            }
        }
        if (Build.VERSION.SDK_INT in 31..32) {
            val am = getSystemService(AlarmManager::class.java)
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                }
            }
        }
    }

    private fun saveTarget() {
        val v = Fmt.parseWeight(etTarget.text?.toString() ?: "")
        val start = Repo.stats(this).startCenti
        val max = if (start > 0) start - 1 else Fmt.MAX_WEIGHT_CENTI
        if (v == null || v < Fmt.MIN_WEIGHT_CENTI || v > max) {
            tilTarget.error = getString(R.string.err_target)
            return
        }
        tilTarget.error = null
        Prefs.setTargetCenti(this, v)
        WidgetUpdater.updateAll(this)
        etTarget.setText(Fmt.kg(v))
        Toast.makeText(this, R.string.target_saved, Toast.LENGTH_SHORT).show()
        offerRename(v)
    }

    /** Ask before changing the home-screen name (vivo may move the icon). */
    private fun offerRename(targetCenti: Long) {
        val n = LauncherName.numberFor(targetCenti)
        if (n == LauncherName.current(this)) return
        val name = getString(R.string.name_fmt, n.toString())
        AlertDialog.Builder(this)
            .setTitle(R.string.rename_title)
            .setMessage(getString(R.string.rename_msg, name))
            .setNegativeButton(R.string.rename_no, null)
            .setPositiveButton(R.string.rename_yes) { _, _ -> LauncherName.apply(this, targetCenti) }
            .show()
    }

    private fun writeText(uri: Uri, text: String) {
        try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            Toast.makeText(this, R.string.exported, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: "Error", Toast.LENGTH_LONG).show()
        }
    }

    private fun doImport(uri: Uri) {
        val parsed = try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: throw IllegalArgumentException("cannot read file")
            Backup.parse(text)
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.import_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.import_confirm_title)
            .setMessage(getString(R.string.import_confirm_msg, parsed.official.size, parsed.extra.size))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.import_json) { _, _ ->
                Repo.replaceAll(this, parsed.targetCenti, parsed.official, parsed.extra)
                WidgetUpdater.updateAll(this)
                etTarget.setText(Fmt.kg(Prefs.targetCenti(this)))
                offerRename(Prefs.targetCenti(this))
                Toast.makeText(this, R.string.imported, Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
