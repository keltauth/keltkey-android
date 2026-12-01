package app.keltkey.testapp.slots

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView

/**
 * The slot occupier app (app-check-on-use §15.2): StrongBox or TEE, a start delay (6 s plus this copy's number),
 * *Start*, *Stop* and the status line of the held operation.
 */
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        fun add(view: android.view.View) = column.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val strongBox = RadioButton(this).apply { text = "StrongBox"; id = 1 }
        val tee = RadioButton(this).apply { text = "TEE"; id = 2 }
        add(RadioGroup(this).apply { addView(strongBox); addView(tee); check(strongBox.id) })
        val delay = EditText(this).apply {
            hint = "Start delay in seconds"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText((6 + BuildConfig.COPY).toString())
        }
        add(TextView(this).apply { text = "Start delay in seconds (6 + copy ${BuildConfig.COPY})" })
        add(delay)
        add(Button(this).apply {
            text = "Start"
            setOnClickListener {
                SlotService.start(this@MainActivity, strongBox.isChecked, delay.text.toString().toIntOrNull() ?: 6)
            }
        })
        add(Button(this).apply {
            text = "Stop"
            setOnClickListener { SlotService.stop(this@MainActivity) }
        })
        status = TextView(this)
        add(status)
        setContentView(column)
    }

    private val refresh = object : Runnable {
        override fun run() {
            status.text = SlotService.status
            handler.postDelayed(this, 500)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }
}
