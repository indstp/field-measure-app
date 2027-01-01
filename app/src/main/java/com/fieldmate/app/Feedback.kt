package com.fieldmate.app

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import com.fieldmate.app.i18n.tr
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import com.google.android.play.core.review.ReviewManagerFactory
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Crash notes kept on the phone. Nothing is sent automatically: after a crash, the next start offers
 * to share the note (for example on WhatsApp or by email). Google Play also reports crashes to the
 * Play Console by itself, at no cost.
 */
object CrashNotes {
    private fun file(context: Context) = File(context.filesDir, "last-crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
                file(app).writeText(
                    "FieldMate $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
                        "${Build.MANUFACTURER} ${Build.MODEL}\n" + java.util.Date() + "\n\n" + sw.toString().take(12000)
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The report from the last crash, if there is one that has not been dealt with. */
    fun pending(context: Context): String? = file(context).takeIf { it.exists() }?.readText()

    fun clear(context: Context) { file(context).delete() }

    fun share(context: Context, report: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "FieldMate crash report")
            .putExtra(Intent.EXTRA_TEXT, report)
        context.startActivity(Intent.createChooser(send, "Send crash report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Asks for a Play Store rating once, after someone has saved a few fields and used the app for a
 * couple of days. Google decides whether the card actually appears, and limits how often.
 */
object RatePrompt {
    fun maybeAsk(activity: Activity, savedFields: Int) {
        if (savedFields < 3) return
        val prefs = activity.getSharedPreferences("feedback", Context.MODE_PRIVATE)
        if (prefs.getBoolean("rateAsked", false)) return
        val installed = runCatching { activity.packageManager.getPackageInfo(activity.packageName, 0).firstInstallTime }.getOrDefault(0L)
        if (System.currentTimeMillis() - installed < 2L * 24 * 3600 * 1000) return
        prefs.edit().putBoolean("rateAsked", true).apply()
        runCatching {
            val manager = ReviewManagerFactory.create(activity)
            manager.requestReviewFlow().addOnCompleteListener { task ->
                if (task.isSuccessful && !activity.isFinishing) manager.launchReviewFlow(activity, task.result)
            }
        }
    }
}

/** Where "Suggest a feature" emails go. Change the address here only. */
const val SUPPORT_EMAIL = "himoralabs@proton.me"

/** Opens the person's email app with a message to the developer, ready to write. Nothing is sent by FieldMate itself. */
fun suggestFeature(context: Context) {
    val about = "FieldMate ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}"
    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
        .putExtra(Intent.EXTRA_SUBJECT, "FieldMate suggestion")
        .putExtra(Intent.EXTRA_TEXT, "\n\n\n$about")
    try {
        context.startActivity(mail)
    } catch (e: ActivityNotFoundException) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("email", SUPPORT_EMAIL))
        Toast.makeText(context, tr("No email app found. The address is copied:") + " " + SUPPORT_EMAIL, Toast.LENGTH_LONG).show()
    }
}

/** The developer's other apps, for the row in Settings. */
object MoreApps {
    /** Turn on once PaperPilot is public on Google Play. Until then its link opens an error page for users. */
    const val PAPERPILOT_IS_PUBLIC = false
    private const val PAPERPILOT = "com.indstp.pdfpocket"

    fun open(context: Context) {
        val page = Uri.parse("https://play.google.com/store/apps/details?id=$PAPERPILOT")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, page)) }
    }
}
