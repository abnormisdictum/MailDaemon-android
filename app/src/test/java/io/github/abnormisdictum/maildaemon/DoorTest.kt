package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.Address
import io.github.abnormisdictum.maildaemon.data.ApiException
import io.github.abnormisdictum.maildaemon.data.MessageDetail
import io.github.abnormisdictum.maildaemon.data.Part
import io.github.abnormisdictum.maildaemon.data.Problem
import io.github.abnormisdictum.maildaemon.data.View
import io.github.abnormisdictum.maildaemon.data.str
import io.github.abnormisdictum.maildaemon.door.DoorAbility
import io.github.abnormisdictum.maildaemon.door.DoorAnswers
import io.github.abnormisdictum.maildaemon.door.DoorError
import io.github.abnormisdictum.maildaemon.door.DoorRequest
import io.github.abnormisdictum.maildaemon.door.MailPictures
import io.github.abnormisdictum.maildaemon.door.SendOnce
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DoorTest {
    private fun refused(work: () -> Unit) = assertEquals(DoorError.BAD_REQUEST, assertThrows(DoorError::class.java) { work() }.code)

    @Test
    fun nothingIsAllowedAtFirst() {
        assertTrue(DoorAbility.fromKeys(emptySet()).isEmpty())
        assertEquals(setOf(DoorAbility.Send), DoorAbility.fromKeys(setOf("send", "unknown")))
    }

    @Test
    fun anIdCannotReachAnotherAddressOnTheServer() {
        for (id in listOf("../me", "m1?from=server", "m1/html", "m 1", "")) refused { DoorRequest.parse("""{"id":"$id"}""").id("id") }
        assertEquals("0191-ab", DoorRequest.parse("""{"id":"0191-ab"}""").id("id"))
    }

    @Test
    fun valuesOfTheWrongKindAreRefused() {
        refused { DoorRequest.parse("not json") }
        refused { DoorRequest.parse("[]") }
        val r = DoorRequest.parse("""{"to":"a@b.test","alsoOnServer":"perhaps","words":["a"],"limit":"many"}""")
        refused { r.texts("to") }
        refused { r.flag("alsoOnServer") }
        refused { r.text("words") }
        refused { r.number("limit") }
        refused { r.needed("subject") }
    }

    @Test
    fun aMailSaysWhereToReplyAndIsCutWhenLong() {
        val mail = MessageDetail(
            id = "m1", fromAddress = "news@b.test", date = "2026-12-07T10:00:00Z", textBody = "x".repeat(DoorAnswers.MAX_TEXT + 1),
            addresses = listOf(Address("to", "", "pat@x.test"), Address("reply-to", "", "answers@b.test")),
        )
        val answer = DoorAnswers.mail(mail)
        assertEquals("answers@b.test", answer.str("replyAddress"))
        assertEquals("news@b.test", DoorAnswers.mail(mail.copy(addresses = null)).str("replyAddress"))
        assertEquals(DoorAnswers.MAX_TEXT, answer.str("text").length)
        assertEquals("true", answer.str("cut"))
        assertEquals("1796637600000", answer.str("at"))
    }

    @Test
    fun aSwitchThatNeedsAnotherGoesOffWithIt() {
        val all = DoorAbility.entries.toSet()
        assertEquals(all, DoorAbility.met(all))
        assertEquals(setOf(DoorAbility.Send), DoorAbility.met(setOf(DoorAbility.Send, DoorAbility.Pictures, DoorAbility.RemotePictures)))
        assertEquals(setOf(DoorAbility.Read), DoorAbility.met(setOf(DoorAbility.Read, DoorAbility.RemotePictures)))
    }

    @Test
    fun aMailWithoutPlainTextOfItsOwnIsHtmlOnly() {
        val html = Part("p1", contentType = "text/html")
        val plain = Part("p2", contentType = "text/plain")
        val mail = MessageDetail(id = "m1", textBody = "Words", view = View("html"), parts = listOf(html))
        assertTrue(mail.htmlOnly)
        assertTrue("only a file", mail.copy(parts = listOf(html, plain.copy(filename = "notes.txt"))).htmlOnly)
        assertTrue("a blank text", mail.copy(textBody = " ", parts = listOf(plain, html)).htmlOnly)
        assertFalse(mail.copy(parts = listOf(plain, html)).htmlOnly)
        assertFalse(mail.copy(view = View("text"), parts = listOf(plain)).htmlOnly)
    }

    @Test
    fun aLongMailIsDrawnInPiecesUpToALimit() {
        assertEquals(listOf(0), MailPictures.tops(1))
        assertEquals(listOf(0), MailPictures.tops(MailPictures.PIECE_HEIGHT))
        assertEquals(listOf(0, 1600), MailPictures.tops(MailPictures.PIECE_HEIGHT + 1))
        assertEquals(MailPictures.MAX_PIECES, MailPictures.tops(1_000_000).size)
    }

    @Test
    fun theLauncherLearnsWhyItFailed() {
        fun code(status: Int) = DoorError.of(ApiException(Problem(status = status))).code
        assertEquals(listOf(DoorError.OFFLINE, DoorError.SIGNED_OUT, DoorError.NOT_FOUND, DoorError.FAILED), listOf(0, 401, 404, 502).map { code(it) })
    }

    @Test
    fun theSameRequestIsCarriedOutOnce() = runBlocking {
        var times = 0
        val once = SendOnce<Int>(this)
        assertEquals(listOf(1, 1, 2), listOf("a", "a", "b").map { id -> once.run(id) { ++times } })
    }
}
