package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.MessageDetail
import io.github.abnormisdictum.maildaemon.data.Rule
import io.github.abnormisdictum.maildaemon.data.isSpamRule
import io.github.abnormisdictum.maildaemon.data.senderSpamRule
import io.github.abnormisdictum.maildaemon.data.spamReason
import io.github.abnormisdictum.maildaemon.data.strictness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamTest {
    @Test
    fun spamRulesAreKnownByWhatTheyDo() {
        assertTrue(Rule(actions = listOf(MailAction("spam"))).isSpamRule)
        assertTrue(Rule(actions = listOf(MailAction("not_spam"))).isSpamRule)
        assertFalse(Rule(actions = listOf(MailAction("star"), MailAction("move"))).isSpamRule)
    }

    @Test
    fun aRuleForASenderNamesTheWholeAddress() {
        val r = senderSpamRule("a@b.example", spam = false)
        assertEquals("not_spam", r.actions.single().type)
        assertEquals("<a@b.example>", r.conditions.single().value) // not also xa@b.example
        assertTrue(senderSpamRule("x".repeat(200) + "@b.example", spam = true).name.length <= 100)
    }

    @Test
    fun aMessageSaysWhyItIsSpam() {
        assertEquals("You marked it as spam.", MessageDetail("1", spam = true, spamBy = "user").spamReason)
        assertEquals("Because the subject shouts; it is only an image. Spam score: 95 of 100.",
            MessageDetail("1", spam = true, spamBy = "filter", spamScore = 95, spamReasons = listOf("the subject shouts", "it is only an image")).spamReason)
        assertEquals("A spam rule matched it.", MessageDetail("1", spam = true, spamBy = "rule").spamReason)
    }

    @Test
    fun strictnessHasNames() {
        assertEquals(listOf("Careful", "Normal", "Strict", "Very strict"), listOf(97, 90, 75, 55).map { strictness(it) })
    }
}
