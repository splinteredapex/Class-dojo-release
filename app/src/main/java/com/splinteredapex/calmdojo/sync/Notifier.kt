package com.splinteredapex.calmdojo.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.splinteredapex.calmdojo.R
import com.splinteredapex.calmdojo.ui.MainActivity

/**
 * One notification at a time, per channel, replaced rather than stacked.
 * Channels: "About my child" (gentle sound), "Class & school" and "Daily digest" (silent).
 */
object Notifier {
    const val CH_CRITICAL = "critical"
    const val CH_CHILD = "about_child"
    const val CH_CLASS = "class_updates"
    const val CH_DIGEST = "digest"
    const val CH_ACCOUNT = "account"

    private const val ID_INSTANT = 1
    private const val ID_DIGEST = 2
    private const val ID_AUTH = 3
    private const val ID_CRITICAL = 4

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_CRITICAL, "Critical", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Closures, cancellations, urgent notices and things due today or tomorrow"
                },
                NotificationChannel(CH_CHILD, "About my child", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Posts and points that are specifically about your child"
                },
                NotificationChannel(CH_CLASS, "Class & school", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "General class and school posts (silent)"
                },
                NotificationChannel(CH_DIGEST, "Daily digest", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "One quiet summary a day"
                },
                NotificationChannel(CH_ACCOUNT, "Sign-in", NotificationManager.IMPORTANCE_LOW),
            )
        )
    }

    private fun canPost(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 33

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun post(
        ctx: Context, id: Int, channel: String, title: String, lines: List<String>,
        calendar: Intent? = null,
    ) {
        if (!canPost(ctx) || lines.isEmpty()) return
        val style = NotificationCompat.InboxStyle().also { s -> lines.take(6).forEach { s.addLine(it) } }
        if (lines.size > 6) style.setSummaryText("+${lines.size - 6} more")
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF5B7F6B.toInt())
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(if (lines.size == 1) NotificationCompat.BigTextStyle().bigText(lines.first()) else style)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (calendar != null) addAction(0, "Add to calendar",
                    PendingIntent.getActivity(ctx, 7, calendar, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            .build()
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }

    fun instant(ctx: Context, lines: List<String>, aboutChild: Boolean, calendar: Intent? = null) = post(
        ctx, ID_INSTANT, if (aboutChild) CH_CHILD else CH_CLASS,
        if (lines.size == 1) "New from school" else "${lines.size} new from school", lines,
        calendar.takeIf { lines.size == 1 }
    )

    fun critical(ctx: Context, lines: List<String>, calendar: Intent? = null) = post(
        ctx, ID_CRITICAL, CH_CRITICAL,
        if (lines.size == 1) "Important from school" else "${lines.size} important updates", lines,
        calendar.takeIf { lines.size == 1 }
    )

    fun digest(ctx: Context, lines: List<String>) =
        post(ctx, ID_DIGEST, CH_DIGEST, "Today at school · ${lines.size} update${if (lines.size == 1) "" else "s"}", lines)

    fun signInAgain(ctx: Context) =
        post(ctx, ID_AUTH, CH_ACCOUNT, "Please sign in again", listOf("Your ClassDojo session has expired. Open the app to sign back in."))
}
