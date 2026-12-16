package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.DeleteChoice
import io.github.abnormisdictum.maildaemon.push.Notifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeleteChoiceTest {
    @Test
    fun unknownOrMissingChoiceAsks() {
        assertEquals(DeleteChoice.Ask, DeleteChoice.fromKey(""))
        assertEquals(DeleteChoice.Ask, DeleteChoice.fromKey("nonsense"))
    }

    @Test
    fun savedChoicesAreFoundByTheirKey() {
        DeleteChoice.entries.forEach { assertEquals(it, DeleteChoice.fromKey(it.key)) }
    }

    @Test
    fun eachChoiceLeadsToItsOwnVerb() {
        assertNull(Notifications.deleteVerb(DeleteChoice.Ask))
        assertEquals(Notifications.VERB_DELETE_HERE, Notifications.deleteVerb(DeleteChoice.Here))
        assertEquals(Notifications.VERB_DELETE_EVERYWHERE, Notifications.deleteVerb(DeleteChoice.Everywhere))
    }
}
