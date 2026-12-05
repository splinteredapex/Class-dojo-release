package com.splinteredapex.calmdojo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SmartTest {
    // Wednesday 3 December 2025
    private val base = LocalDate.of(2025, 12, 3)

    private fun post(body: String, private: Boolean = false, sender: String = "Miss Lister", context: String? = "Woodland") = Post(
        id = "p1", time = base.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant(),
        sender = sender, context = context, avatarUrl = null, body = body, isPrivate = private,
        attachments = emptyList(), likeCount = 0, commentCount = 0, type = null, taggedIds = emptySet(),
    )

    @Test fun ukLongDate() {
        val f = DateFinder.find("Nativity is on Friday 12th December at 2pm.", base)
        assertEquals(LocalDate.of(2025, 12, 12), f.single().date)
        assertEquals(LocalTime.of(14, 0), f.single().start)
    }

    @Test fun timeRange() {
        val f = DateFinder.find("Christmas fair 19th Dec, 3.15pm - 4.30pm", base).single()
        assertEquals(LocalDate.of(2025, 12, 19), f.date)
        assertEquals(LocalTime.of(15, 15), f.start)
        assertEquals(LocalTime.of(16, 30), f.end)
    }

    @Test fun numericDayFirst() {
        assertEquals(LocalDate.of(2026, 1, 5), DateFinder.find("Back to school 5/1/26", base).single().date)
        assertEquals(LocalDate.of(2026, 1, 7), DateFinder.find("Forms back by 7/1", base).single().date)
    }

    @Test fun relativeDays() {
        assertEquals(base.plusDays(1), DateFinder.find("PE tomorrow", base).single().date)
        assertEquals(LocalDate.of(2025, 12, 5), DateFinder.find("Non-uniform day this Friday", base).single().date)
    }

    @Test fun pastSentenceIgnoresWeekday() {
        val i = Classifier.analyze(post("Thank you to everyone who came on Friday, it was lovely."), null, "Ella")!!
        assertTrue(i.events.isEmpty())
        assertEquals(Category.INFO, i.category)
    }

    @Test fun bringTomorrowIsCritical() {
        val i = Classifier.analyze(post("Please bring a named water bottle tomorrow."), null, "Ella")!!
        assertEquals(ActionKind.BRING, i.actions.single().kind)
        assertEquals(base.plusDays(1), i.actions.single().due)
        assertEquals(Category.CRITICAL, i.category)
    }

    @Test fun closureIsCritical() {
        assertEquals(Category.CRITICAL, Classifier.analyze(post("Due to snow the school will be closed today."), null, null)!!.category)
    }

    @Test fun paymentAction() {
        val i = Classifier.analyze(post("Trip to the Manx Museum on 15th January.\nPlease pay £5 on ParentPay by 9th January."), null, null)!!
        val pay = i.actions.single { it.kind == ActionKind.PAY }
        assertEquals(LocalDate.of(2026, 1, 9), pay.due)
        assertTrue(i.events.any { it.date == LocalDate.of(2026, 1, 15) })
    }

    @Test fun mentionsChild() {
        val i = Classifier.analyze(post("Well done to Ella and Sam for great reading!"), null, "Ella")!!
        assertEquals(Category.ABOUT, i.category)
    }

    @Test fun privateIsAbout() {
        assertEquals(Category.ABOUT, Classifier.analyze(post("Lovely work today", private = true), null, "Ella")!!.category)
    }

    @Test fun promoHidden() {
        assertNull(Classifier.analyze(post("See what Plus means to families. Try for free", sender = "ClassDojo Plus", context = "From ClassDojo"), null, null))
    }

    @Test fun eventCategory() {
        val i = Classifier.analyze(post("Christmas Jumper Day\nOn Thursday 11th December children can wear a festive jumper."), null, null)
        assertNotNull(i)
        assertEquals("Christmas Jumper Day", i!!.events.single().title)
    }
}
