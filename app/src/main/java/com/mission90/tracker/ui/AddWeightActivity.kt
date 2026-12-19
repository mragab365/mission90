package com.mission90.tracker.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.format.DateFormat
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.mission90.tracker.R
import com.mission90.tracker.data.ExtraContext
import com.mission90.tracker.data.Repo
import com.mission90.tracker.util.Fmt
import com.mission90.tracker.util.VoiceParse
import com.mission90.tracker.voice.VoiceCapture
import com.mission90.tracker.voice.WhisperEngine
import com.mission90.tracker.widget.WidgetUpdater
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AddWeightActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_ID = "id"
        private const val EXTRA_VOICE = "voice"
        private const val MODE_OFFICIAL = "official"
        private const val MODE_EXTRA = "extra"
        private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun officialIntent(ctx: Context, id: Long?, voice: Boolean = false): Intent =
            Intent(ctx, AddWeightActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_OFFICIAL)
                .putExtra(EXTRA_VOICE, voice)
                .also { if (id != null) it.putExtra(EXTRA_ID, id) }

        fun extraIntent(ctx: Context, id: Long?): Intent =
            Intent(ctx, AddWeightActivity::class.java).putExtra(EXTRA_MODE, MODE_EXTRA).also {
                if (id != null) it.putExtra(EXTRA_ID, id)
            }
    }

    private var mode = MODE_OFFICIAL
    private var editId: Long? = null
    private var date: LocalDate = LocalDate.now()
    private var time: LocalTime = LocalTime.now().withSecond(0).withNano(0)

    private lateinit var toolbar: MaterialToolbar
    private lateinit var tilWeight: TextInputLayout
    private lateinit var etWeight: TextInputEditText
    private lateinit var tilDate: TextInputLayout
    private lateinit var etDate: TextInputEditText
    private lateinit var tilTime: TextInputLayout
    private lateinit var etTime: TextInputEditText
    private lateinit var etNote: TextInputEditText
    private lateinit var rgContext: RadioGroup
    private lateinit var contextBox: LinearLayout
    private lateinit var cbConfirm: MaterialCheckBox
    private lateinit var tvPrev: TextView
    private lateinit var tvDiff: TextView
    private lateinit var tvRulesTitle: TextView
    private lateinit var tvRules: TextView

    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != RESULT_OK) return@registerForActivityResult
        handleHeard(res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty())
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoice()
        else Toast.makeText(this, R.string.voice_need_mic, Toast.LENGTH_LONG).show()
    }

    private val capture by lazy { VoiceCapture(this) }

    private fun handleHeard(heard: List<String>) {
        val w = heard.firstNotNullOfOrNull { VoiceParse.weight(it) }
        if (w != null) {
            etWeight.setText(Fmt.kg(w))
            tilWeight.error = null
            Toast.makeText(this, getString(R.string.voice_heard, Fmt.kg(w)), Toast.LENGTH_LONG).show()
        } else {
            AlertDialog.Builder(this)
                .setMessage(getString(R.string.voice_not_understood, heard.firstOrNull() ?: ""))
                .setPositiveButton(R.string.voice_try_again) { _, _ -> startVoice() }
                .setNegativeButton(R.string.voice_type) { _, _ -> etWeight.requestFocus() }
                .show()
        }
    }

    /** On-phone AI (any language, offline). Falls back to Google voice if the AI is not in this build. */
    private fun startVoice() {
        if (!WhisperEngine.available(this)) {
            startGoogleVoice()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        capture.start { text -> handleHeard(if (text.isNullOrBlank()) emptyList() else listOf(text)) }
    }

    private fun startGoogleVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt))
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        try {
            speech.launch(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_weight)

        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_OFFICIAL
        editId = intent.getLongExtra(EXTRA_ID, -1L).takeIf { it > 0 }

        toolbar = findViewById(R.id.toolbar)
        tilWeight = findViewById(R.id.til_weight)
        etWeight = findViewById(R.id.et_weight)
        tilDate = findViewById(R.id.til_date)
        etDate = findViewById(R.id.et_date)
        tilTime = findViewById(R.id.til_time)
        etTime = findViewById(R.id.et_time)
        etNote = findViewById(R.id.et_note)
        rgContext = findViewById(R.id.rg_context)
        contextBox = findViewById(R.id.context_box)
        cbConfirm = findViewById(R.id.cb_confirm)
        tvPrev = findViewById(R.id.tv_prev)
        tvDiff = findViewById(R.id.tv_diff_preview)
        tvRulesTitle = findViewById(R.id.tv_rules_title)
        tvRules = findViewById(R.id.tv_rules)

        toolbar.setNavigationOnClickListener { finish() }

        val id = editId
        if (id != null) {
            if (mode == MODE_OFFICIAL) {
                Repo.officialById(this, id)?.let {
                    etWeight.setText(Fmt.kg(it.weightCenti))
                    date = it.date
                    etNote.setText(it.note)
                    cbConfirm.isChecked = true
                }
            } else {
                Repo.extraById(this, id)?.let {
                    etWeight.setText(Fmt.kg(it.weightCenti))
                    date = it.date
                    runCatching { time = LocalTime.parse(it.time) }
                    etNote.setText(it.note)
                    rgContext.check(radioFor(it.context))
                }
            }
        }
        if (rgContext.checkedRadioButtonId == View.NO_ID) rgContext.check(R.id.rb_other)

        etDate.setOnClickListener { pickDate() }
        etTime.setOnClickListener { pickTime() }
        etWeight.doAfterTextChanged { updatePreview() }
        findViewById<MaterialButton>(R.id.btn_save).setOnClickListener { onSave() }

        tilWeight.setEndIconOnClickListener { startVoice() }

        applyMode()

        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_VOICE, false)) startVoice()
    }

    private fun applyMode() {
        val official = mode == MODE_OFFICIAL
        toolbar.title = getString(
            when {
                official && editId != null -> R.string.title_edit_official
                official -> R.string.title_add_official
                editId != null -> R.string.title_edit_extra
                else -> R.string.title_add_extra
            }
        )
        tvRulesTitle.text = getString(if (official) R.string.official_rules_title else R.string.extra_rules_title)
        tvRules.text = getString(if (official) R.string.official_rules else R.string.extra_rules)
        tilTime.visibility = if (official) View.GONE else View.VISIBLE
        contextBox.visibility = if (official) View.GONE else View.VISIBLE
        cbConfirm.visibility = if (official) View.VISIBLE else View.GONE
        tvPrev.visibility = if (official) View.VISIBLE else View.GONE
        tvDiff.visibility = if (official) View.VISIBLE else View.GONE
        refreshDateTime()
    }

    private fun refreshDateTime() {
        etDate.setText(Fmt.date(date))
        etTime.setText(time.format(TIME_FMT))
        updatePreview()
    }

    private fun previousOfficial() =
        Repo.official(this).filter { it.date < date && it.id != editId }.lastOrNull()

    private fun updatePreview() {
        if (mode != MODE_OFFICIAL) return
        val prev = previousOfficial()
        if (prev == null) {
            tvPrev.text = getString(R.string.first_entry)
            tvDiff.text = ""
            return
        }
        tvPrev.text = getString(R.string.previous_official, Fmt.kgUnit(this, prev.weightCenti), Fmt.date(prev.date))
        val w = Fmt.parseWeight(etWeight.text?.toString() ?: "")
        if (Fmt.validWeight(w)) {
            val d = w!! - prev.weightCenti
            tvDiff.text = getString(R.string.diff_preview, Fmt.diff(this, d))
            tvDiff.setTextColor(getColor(Fmt.diffColor(d)))
        } else {
            tvDiff.text = ""
        }
    }

    private fun pickDate() {
        val dlg = DatePickerDialog(
            this,
            { _, y, m, d ->
                date = LocalDate.of(y, m + 1, d)
                tilDate.error = null
                refreshDateTime()
            },
            date.year, date.monthValue - 1, date.dayOfMonth
        )
        dlg.datePicker.maxDate = LocalDate.now().plusDays(1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1
        dlg.show()
    }

    private fun pickTime() {
        TimePickerDialog(
            this,
            { _, h, m ->
                time = LocalTime.of(h, m)
                refreshDateTime()
            },
            time.hour, time.minute, DateFormat.is24HourFormat(this)
        ).show()
    }

    private fun radioFor(c: ExtraContext): Int = when (c) {
        ExtraContext.AFTER_EXERCISE -> R.id.rb_exercise
        ExtraContext.AFTER_WALKING -> R.id.rb_walking
        ExtraContext.AFTER_EATING -> R.id.rb_eating
        ExtraContext.OTHER -> R.id.rb_other
    }

    private fun selectedContext(): ExtraContext = when (rgContext.checkedRadioButtonId) {
        R.id.rb_exercise -> ExtraContext.AFTER_EXERCISE
        R.id.rb_walking -> ExtraContext.AFTER_WALKING
        R.id.rb_eating -> ExtraContext.AFTER_EATING
        else -> ExtraContext.OTHER
    }

    private fun onSave() {
        val centi = Fmt.parseWeight(etWeight.text?.toString() ?: "")
        if (!Fmt.validWeight(centi)) {
            tilWeight.error = getString(R.string.err_weight)
            return
        }
        tilWeight.error = null
        if (date.isAfter(LocalDate.now())) {
            tilDate.error = getString(R.string.err_future)
            return
        }
        tilDate.error = null
        val note = etNote.text?.toString()?.trim() ?: ""
        if (mode == MODE_OFFICIAL) saveOfficial(centi!!, note) else saveExtra(centi!!, note)
    }

    private fun saveOfficial(centi: Long, note: String) {
        if (!cbConfirm.isChecked) {
            val b = AlertDialog.Builder(this)
                .setTitle(R.string.not_confirmed_title)
                .setMessage(R.string.not_confirmed_msg)
                .setNegativeButton(R.string.cancel, null)
            if (editId == null) {
                b.setPositiveButton(R.string.switch_to_extra) { _, _ ->
                    mode = MODE_EXTRA
                    applyMode()
                }
            }
            b.show()
            return
        }
        val existing = Repo.officialByDate(this, date)
        if (existing != null && existing.id != editId) {
            AlertDialog.Builder(this)
                .setTitle(R.string.duplicate_title)
                .setMessage(getString(R.string.duplicate_msg, Fmt.date(date), Fmt.kgUnit(this, existing.weightCenti)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.replace) { _, _ -> doSaveOfficial(centi, note, existing.id) }
                .show()
        } else {
            doSaveOfficial(centi, note, null)
        }
    }

    private fun doSaveOfficial(centi: Long, note: String, replaceId: Long?) {
        Repo.saveOfficial(this, editId, centi, date, note, replaceId)
        WidgetUpdater.updateAll(this)
        val row = Repo.history(this).firstOrNull { it.entry.date == date }
        val msg = if (row?.diffCenti == null) getString(R.string.saved_first)
        else getString(R.string.saved_official, Fmt.diff(this, row.diffCenti))
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        finish()
    }

    private fun saveExtra(centi: Long, note: String) {
        Repo.saveExtra(this, editId, centi, date, time.format(TIME_FMT), selectedContext(), note)
        Toast.makeText(this, R.string.saved_extra, Toast.LENGTH_LONG).show()
        finish()
    }
}
