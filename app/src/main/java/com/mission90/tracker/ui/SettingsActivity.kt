package com.mission90.tracker.ui

import android.net.Uri
import android.os.Bundle
import android.widget.RadioGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.mission90.tracker.R
import com.mission90.tracker.data.Backup
import com.mission90.tracker.data.Prefs
import com.mission90.tracker.data.Repo
import com.mission90.tracker.util.Fmt
import com.mission90.tracker.widget.WidgetUpdater
import java.time.LocalDate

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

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
                    Toast.makeText(this, R.string.reset_done, Toast.LENGTH_SHORT).show()
                }
                .show()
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
                Toast.makeText(this, R.string.imported, Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
