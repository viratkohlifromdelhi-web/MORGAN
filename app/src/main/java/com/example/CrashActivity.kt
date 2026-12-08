package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Ultra-lightweight crash diagnostics Activity running in its own ":crash" process.
 * Uses strictly plain Android Views (zero Jetpack Compose, zero Firebase, zero Material3)
 * so it can NEVER fail or enter a crash loop when displaying an unexpected startup/runtime error.
 */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val errorTitle = intent.getStringExtra(EXTRA_ERROR_TITLE) ?: "Unexpected Error"
        val errorSummary = intent.getStringExtra(EXTRA_ERROR_SUMMARY) ?: "The app encountered an unexpected issue."
        val stackTrace = intent.getStringExtra(EXTRA_STACK_TRACE) ?: "No stack trace captured."
        val deviceBanner = buildString {
            append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n")
            append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
            append("Package: ").append(packageName)
        }
        val fullCopyPayload = buildString {
            append("=== Morgan Crash Diagnostics ===\n")
            append(deviceBanner).append("\n")
            append("Error: ").append(errorTitle).append(" — ").append(errorSummary).append("\n\n")
            append(stackTrace)
        }

        val dp = { value: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value.toFloat(),
                resources.displayMetrics
            ).toInt()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0B0E"))
            setPadding(dp(20), dp(42), dp(20), dp(24))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val badge = TextView(this).apply {
            text = "MORGAN DIAGNOSTICS"
            setTextColor(Color.parseColor("#FF9F1C"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
        }
        root.addView(badge)

        val heading = TextView(this).apply {
            text = "Something went wrong"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(4))
        }
        root.addView(heading)

        val summaryView = TextView(this).apply {
            text = "$errorTitle: $errorSummary"
            setTextColor(Color.parseColor("#F87171"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(summaryView)

        val deviceView = TextView(this).apply {
            text = deviceBanner
            setTextColor(Color.parseColor("#A1A1AA"))
            textSize = 12f
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(deviceView)

        val traceCardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#16161F"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.parseColor("#2E2E3E"))
        }

        val scrollView = ScrollView(this).apply {
            background = traceCardBg
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val traceView = TextView(this).apply {
            text = stackTrace
            setTextColor(Color.parseColor("#E4E4E7"))
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        scrollView.addView(traceView)
        root.addView(scrollView)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val copyBg = GradientDrawable().apply {
            setColor(Color.parseColor("#9B5DE5"))
            cornerRadius = dp(14).toFloat()
        }
        val copyButton = Button(this).apply {
            text = "Copy Error"
            setTextColor(Color.WHITE)
            isAllCaps = false
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = copyBg
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, dp(50), 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Morgan Crash Report", fullCopyPayload))
                Toast.makeText(this@CrashActivity, "Error details copied", Toast.LENGTH_SHORT).show()
            }
        }

        val restartBg = GradientDrawable().apply {
            setColor(Color.parseColor("#272734"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.parseColor("#4B4B62"))
        }
        val restartButton = Button(this).apply {
            text = "Restart App"
            setTextColor(Color.WHITE)
            isAllCaps = false
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = restartBg
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, dp(50), 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                val relaunch = Intent(this@CrashActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(relaunch)
                finish()
            }
        }

        buttonRow.addView(copyButton)
        buttonRow.addView(restartButton)
        root.addView(buttonRow)

        setContentView(root)
    }

    companion object {
        const val EXTRA_ERROR_TITLE = "extra_error_title"
        const val EXTRA_ERROR_SUMMARY = "extra_error_summary"
        const val EXTRA_STACK_TRACE = "extra_stack_trace"
    }
}
