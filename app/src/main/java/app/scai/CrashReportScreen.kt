package app.scai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Crash report shown with plain Android views (no Compose, no app graph), so it still works when
 * the normal UI or the app's start-up is what fails. The text can be copied or shared, so the
 * report reaches the developer even without a computer or adb.
 */
object CrashReportScreen {

    /** @param onContinue null when the app cannot continue (start-up failed). */
    fun show(activity: Activity, report: String, onContinue: (() -> Unit)?) {
        val vi = isVietnamese(activity)
        fun tr(en: String, viText: String) = if (vi) viText else en
        val pad = (16 * activity.resources.displayMetrics.density).toInt()

        val title = TextView(activity).apply {
            text = tr("SCAI stopped unexpectedly", "SCAI đã bị dừng đột ngột")
            setTextColor(Color.WHITE); textSize = 20f; setTypeface(typeface, Typeface.BOLD)
        }
        val hint = TextView(activity).apply {
            text = tr(
                "Please copy or share this report and send it to the developer. It contains no passwords or personal files.",
                "Hãy sao chép hoặc chia sẻ báo cáo này và gửi cho nhà phát triển. Báo cáo không chứa mật khẩu hay tệp cá nhân.",
            )
            setTextColor(Color.rgb(200, 200, 200)); textSize = 14f; setPadding(0, pad / 2, 0, pad / 2)
        }
        val body = TextView(activity).apply {
            text = report
            setTextColor(Color.rgb(230, 230, 230)); textSize = 11f; typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        val scroll = ScrollView(activity).apply {
            addView(body)
            setBackgroundColor(Color.rgb(24, 24, 24)); setPadding(pad / 2, pad / 2, pad / 2, pad / 2)
        }
        val buttons = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            setPadding(0, pad / 2, 0, 0)
            addView(button(activity, tr("Copy", "Sao chép")) {
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SCAI crash report", report))
                Toast.makeText(activity, tr("Copied", "Đã sao chép"), Toast.LENGTH_SHORT).show()
            })
            addView(button(activity, tr("Share", "Chia sẻ")) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "SCAI crash report")
                    .putExtra(Intent.EXTRA_TEXT, report)
                runCatching { activity.startActivity(Intent.createChooser(send, tr("Share report", "Chia sẻ báo cáo"))) }
            })
            if (onContinue != null) addView(button(activity, tr("Open SCAI", "Mở SCAI")) { onContinue() })
            else addView(button(activity, tr("Close", "Đóng")) { activity.finish() })
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(pad, pad * 2, pad, pad * 2)
            fitsSystemWindows = true
            addView(title); addView(hint)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(buttons)
        }
        activity.setContentView(root)
    }

    private fun button(context: Context, label: String, onClick: () -> Unit) = Button(context).apply {
        text = label; isAllCaps = false
        setOnClickListener(View.OnClickListener { onClick() })
    }

    private fun isVietnamese(context: Context): Boolean {
        val stored = runCatching { app.scai.settings.SettingsRepository.storedLanguage(context) }.getOrNull()
        val lang = stored ?: context.resources.configuration.locales[0]?.language ?: Locale.getDefault().language
        return lang.startsWith("vi")
    }
}
