package app.scai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Crash report shown with plain Android views (no Compose, no app graph), so it still works when
 * the normal UI or the app's start-up is what fails. The text can be copied or shared, so the
 * report reaches the developer even without a computer or adb.
 */
object CrashReportScreen {

    /** @param onContinue null when the app cannot continue (start-up failed). */
    fun show(activity: Activity, report: String, onContinue: (() -> Unit)?) = with(activity) {
        val title = text(R.string.crash_title, 24f, R.color.report_text).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
        val hint = text(R.string.crash_body, 15f, R.color.report_text_soft).apply { setLineSpacing(0f, 1.2f) }
        val body = TextView(this).apply {
            text = report
            setTextColor(getColor(R.color.report_text_soft)); textSize = 11f; typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        val scroll = ScrollView(this).apply {
            background = panel(R.color.report_surface, 24f)
            setPadding(dp(16), dp(14), dp(16), dp(14)); clipToOutline = true
            addView(body)
        }
        val copy = button(R.string.crash_copy, main = false) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SCAI crash report", report))
            Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show()
        }
        val send = button(R.string.crash_share, main = false) {
            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "SCAI crash report").putExtra(Intent.EXTRA_TEXT, report)
            runCatching { startActivity(Intent.createChooser(intent, getString(R.string.crash_share))) }
        }
        val onward = button(if (onContinue != null) R.string.crash_open else R.string.crash_close, main = true) { if (onContinue != null) onContinue() else finish() }
        val pair = LinearLayout(this).apply {
            addView(copy, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(10) })
            addView(send, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.window_dark))
            addView(title); addView(hint, wide(top = 8))
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(16); bottomMargin = dp(16) })
            addView(pair); addView(onward, wide(top = 10).apply { height = dp(50) })
            // The app draws edge to edge: keep the text clear of the system bars and the camera cut-out.
            setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION") v.setPadding(dp(20) + insets.systemWindowInsetLeft, dp(20) + insets.systemWindowInsetTop, dp(20) + insets.systemWindowInsetRight, dp(16) + insets.systemWindowInsetBottom)
                insets
            }
            setPadding(dp(20), dp(20), dp(20), dp(16))
        }
        setContentView(root)
        root.requestApplyInsets()
    }

    private fun Context.dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    private fun Context.wide(top: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun Context.panel(color: Int, radius: Float) = GradientDrawable().apply { setColor(getColor(color)); cornerRadius = radius * resources.displayMetrics.density }
    private fun Context.text(id: Int, size: Float, color: Int) = TextView(this).apply { setText(id); textSize = size; setTextColor(getColor(color)) }

    private fun Context.button(label: Int, main: Boolean, onClick: () -> Unit) = Button(this).apply {
        setText(label); isAllCaps = false; textSize = 15f; stateListAnimator = null
        setTextColor(getColor(R.color.report_text))
        background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), panel(if (main) R.color.report_accent else R.color.report_surface, 25f), null)
        setOnClickListener { onClick() }
    }
}
