package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.MessageSummary
import io.github.abnormisdictum.maildaemon.data.baseSubject
import io.github.abnormisdictum.maildaemon.data.buildThreads
import io.github.abnormisdictum.maildaemon.data.threadRows
import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadsTest {
    private fun m(id: String, subject: String, account: String = "a", mid: String = "", irt: String = "", refs: String = "") =
        MessageSummary(id = id, accountId = account, subject = subject, messageId = mid, inReplyTo = irt, references = refs)

    private fun ids(l: List<MessageSummary>) = buildThreads(l).map { t -> t.messages.joinToString(",") { it.id } }

    @Test
    fun headersTieAThreadTogether() {
        val t = buildThreads(listOf(
            m("3", "Re: Plans", mid = "<c@x>", irt = "<b@x>", refs = "<a@x> <b@x>"),
            m("9", "Lunch", mid = "<z@x>"),
            m("2", "Re: Plans", mid = "<b@x>", irt = "<a@x>", refs = "<a@x>"),
            m("1", "Plans", mid = "<a@x>"),
        ))
        assertEquals(listOf("3,2,1", "9"), t.map { it.messages.joinToString(",") { x -> x.id } })
        assertEquals("3", t[0].head.id)
    }

    @Test
    fun repliesToAMissingMessageStillJoin() {
        assertEquals(listOf("1,2"), ids(listOf(
            m("1", "Re: Offer", mid = "<r1@x>", irt = "<root@x>", refs = "<root@x>"),
            m("2", "Re: Offer", mid = "<r2@x>", irt = "<root@x>", refs = "<root@x>"),
        )))
    }

    @Test
    fun subjectFallbackNeedsAReplyAndTheSameAccount() {
        assertEquals(listOf("1,2", "3", "4"), ids(listOf(
            m("1", "Re: Invoice 7"), m("2", "Invoice 7"), m("3", "Invoice 8"), m("4", "Invoice 8", account = "b"),
        )))
    }

    @Test
    fun baseSubjectStripsPrefixes() {
        assertEquals("hello there", baseSubject("RE: Fwd:  Hello   there"))
    }

    @Test
    fun openConversationsShowAllTheirMessages() {
        val threads = buildThreads(listOf(
            m("1", "Re: Plans", mid = "<b@x>", irt = "<a@x>"),
            m("2", "Plans", mid = "<a@x>"),
            m("3", "Lunch"),
        ))
        val closed = threadRows(threads, emptyList())
        assertEquals(listOf("1", "3"), closed.map { it.msg.id })
        assertEquals(listOf("1,2", "3"), closed.map { it.selectIds.joinToString(",") })
        val open = threadRows(threads, listOf("1"))
        assertEquals(listOf("1", "2", "3"), open.map { it.msg.id })
        assertEquals(listOf(false, true, false), open.map { it.child })
        assertEquals(listOf("2"), open[1].selectIds)
    }
}
