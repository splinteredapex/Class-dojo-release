package com.splinteredapex.calmdojo.sync

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import com.splinteredapex.calmdojo.data.EventItem
import com.splinteredapex.calmdojo.data.Post
import java.time.ZoneId

object CalendarLink {
    fun intent(e: EventItem, post: Post?): Intent {
        val zone = ZoneId.systemDefault()
        val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, e.title)
            .putExtra(CalendarContract.Events.DESCRIPTION,
                listOfNotNull(post?.body, post?.let { "— ${it.sender}${it.context?.let { c -> ", $c" } ?: ""} via ClassDojo" })
                    .joinToString("\n\n"))
        if (e.start == null) {
            val begin = e.date.atStartOfDay(zone).toInstant().toEpochMilli()
            i.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        } else {
            val start = e.date.atTime(e.start).atZone(zone)
            val end = e.end?.let { e.date.atTime(it).atZone(zone) } ?: start.plusHours(1)
            i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.toInstant().toEpochMilli())
        }
        return i
    }

    fun open(ctx: Context, e: EventItem, post: Post?) {
        try { ctx.startActivity(intent(e, post)) }
        catch (_: Exception) { Toast.makeText(ctx, "No calendar app found", Toast.LENGTH_SHORT).show() }
    }
}
