package com.mission90.tracker.water

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.mission90.tracker.R

/** Full-screen water reminder. It only closes with the OK button. */
class WaterReminderActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_water_reminder)

        findViewById<MaterialButton>(R.id.btn_water_ok).setOnClickListener {
            Water.confirm(this)
            Toast.makeText(this, getString(R.string.water_done, Water.glassesToday(this)), Toast.LENGTH_SHORT).show()
            finish()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                Toast.makeText(this@WaterReminderActivity, R.string.water_back_hint, Toast.LENGTH_SHORT).show()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (!Water.pending(this)) {
            finish()
            return
        }
        findViewById<TextView>(R.id.tv_water_count).text = getString(R.string.water_today, Water.glassesToday(this))
    }
}
