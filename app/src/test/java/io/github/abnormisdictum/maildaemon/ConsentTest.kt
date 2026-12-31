package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.jsonOf
import io.github.abnormisdictum.maildaemon.data.str
import io.github.abnormisdictum.maildaemon.door.Codes
import io.github.abnormisdictum.maildaemon.door.Diary
import io.github.abnormisdictum.maildaemon.door.DoorAnswers
import io.github.abnormisdictum.maildaemon.door.DoorError
import io.github.abnormisdictum.maildaemon.door.DoorRequest
import io.github.abnormisdictum.maildaemon.door.HideCodes
import io.github.abnormisdictum.maildaemon.door.MailTool
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** The codes of the user's yes, the list of what was done, and what an assistant writes and gets. */
class ConsentTest {
    private var time = 1_000L
    private val codes = Codes { time }
    private val values = jsonOf("id" to "m1")

    private fun make() = codes.make(MailTool.DeleteMail, values, "Delete it?")
    private fun take(code: String, tool: MailTool = MailTool.DeleteMail, given: JsonObject = values) = codes.take(code, tool, given)

    @Test
    fun aCodeWorksOnceAndForThatActionAlone() {
        make().let { assertEquals("Delete it?", take(it)); assertNull(take(it)) }
        make().let { assertNull(take(it, tool = MailTool.MoveMail)); assertNull(take(it)) }
        make().let { assertNull(take(it, given = jsonOf("id" to "m2"))); assertNull(take(it)) }
        assertNull(take("made up"))
        assertNotEquals(make(), make())
        assertNull("after a restart", Codes { time }.take(make(), MailTool.DeleteMail, values))
    }

    @Test
    fun aCodeWorksForFiveMinutes() {
        val (one, other) = make() to make()
        time += Codes.LIFE_MS
        assertEquals("Delete it?", take(one))
        time++
        assertNull(take(other))
    }

    @Test
    fun onlyTheLatestQuestionsAreKept() {
        val all = List(Codes.MOST + 1) { make() }
        assertNull(take(all.first()))
        assertTrue(all.drop(1).all { take(it) != null })
    }

    @Test
    fun twoCallsAtOnceCannotBothUseACode() {
        val pool = Executors.newFixedThreadPool(8)
        repeat(200) {
            val code = make()
            assertEquals(1, pool.invokeAll(List(8) { Callable { take(code) } }).count { it.get() != null })
        }
        pool.shutdown()
    }

    @Test
    fun deedsAreKeptForThirtyDays() {
        val file = File.createTempFile("deeds", ".jsonl").apply { delete() }
        var now = 1_800_000_000_000L
        val diary = Diary(file) { now }
        assertTrue(diary.read().isEmpty())
        diary.note("Delete a mail: “A\nB”", "Done.")
        now += 20L * 24 * 3600 * 1000
        diary.note("Send a mail", "Done.")
        assertEquals(listOf("Delete a mail: “A\nB”", "Send a mail"), diary.read().map { it.what })
        now += 11L * 24 * 3600 * 1000
        assertEquals(listOf("Send a mail"), diary.read().map { it.what })
        repeat(Diary.MOST + 5) { diary.note("$it", "") }
        assertEquals(Diary.MOST, diary.read().size)
        diary.clear()
        assertTrue(diary.read().isEmpty())
    }

    @Test
    fun loginCodesAreHiddenAlsoWhenTheSubjectGivesThemAway() {
        val hidden = HideCodes.inMail(jsonOf("subject" to "Your login code", "text" to "It is 481516.", "id" to "0191"))
        assertEquals("It is [code hidden]." to "0191", hidden.str("text") to hidden.str("id"))
        assertEquals("Order 481516 is on its way", HideCodes.inMail(jsonOf("text" to "Order 481516 is on its way")).str("text"))
        assertFalse(HideCodes.areIn("Your order 481516"))
    }

    @Test
    fun anAssistantGetsReadableTimesAndNoEmptyFields() {
        val mail = DoorAnswers.forAgent(jsonOf("mails" to listOf(mapOf("id" to "m1", "from" to "", "at" to 1_796_637_600_000L, "unread" to false)), "more" to true))
        assertTrue("$mail", Regex("""\{"mails":\[\{"id":"m1","time":"2026-12-07T\d\d:00[^"]*","unread":false}],"more":true}""").matches(mail.toString()))
    }

    @Test
    fun whatAnAssistantWritesIsReadStrictly() {
        fun refused(work: () -> Unit) = assertEquals(DoorError.BAD_REQUEST, assertThrows(DoorError::class.java) { work() }.code)
        val r = DoorRequest.parse("""{"to":"a@x.test, b@x.test;","cc":"Sam","bcc":"a@x.test\nb@x.test","one":"yes","two":"perhaps","since":"2026-12-27","until":"soon"}""")
        assertEquals(listOf("a@x.test", "b@x.test"), r.addresses("to"))
        refused { r.addresses("cc") }
        refused { r.addresses("bcc") }
        assertTrue(r.yes("one") && !r.yes("missing"))
        refused { r.yes("two") }
        assertEquals("2026-12-27", r.day("since"))
        refused { r.day("until") }
    }
}
