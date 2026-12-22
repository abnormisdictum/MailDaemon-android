package io.github.abnormisdictum.maildaemon

import io.github.abnormisdictum.maildaemon.data.Condition
import io.github.abnormisdictum.maildaemon.data.Rule
import io.github.abnormisdictum.maildaemon.ui.suggestedName
import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestedNameTest {
    private fun name(field: String, op: String, value: String) = suggestedName(Rule(conditions = listOf(Condition(field, op, value))))

    @Test
    fun aRuleNobodyNamedIsNamedAfterItsFirstCondition() {
        assertEquals("Sender contains news@", name("from", "contains", "news@"))
        assertEquals("Sender rule", name("from", "contains", ""))
        assertEquals("Folder rule", name("folder", "is", "0b1c-an-id"))
        assertEquals(100, name("subject", "is", "x".repeat(300)).length)
    }
}
