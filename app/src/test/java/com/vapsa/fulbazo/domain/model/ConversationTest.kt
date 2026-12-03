package com.vapsa.fulbazo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationTest {

    @Test
    fun directChat_isTheSameFromBothSides() {
        assertEquals(Conversation.direct("luis", "ana"), Conversation.direct("ana", "luis"))
        assertEquals("chat_ana_luis", Conversation.direct("luis", "ana").key)
        assertEquals("ana", Conversation.direct("ana", "luis").otherThan("luis"))
    }

    @Test
    fun key_roundTrips() {
        val group = Conversation.Group("g1")
        val direct = Conversation.direct("ana", "luis")
        assertEquals(group, Conversation.fromKey(group.key))
        assertEquals(direct, Conversation.fromKey(direct.key))
    }

    @Test
    fun invalidKeys_areRejected() {
        assertNull(Conversation.fromKey("partido_1"))
        assertNull(Conversation.fromKey("grupo_"))
        assertNull(Conversation.fromKey("chat_ana"))
        assertNull(Conversation.fromKey("chat_ana_ana"))
        assertNull(Conversation.fromKey("chat_a_b_c"))
    }
}
