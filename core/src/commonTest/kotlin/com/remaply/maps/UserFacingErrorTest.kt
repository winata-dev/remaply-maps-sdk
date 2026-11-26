package com.remaply.maps

import com.remaply.maps.util.ErrorCopy
import com.remaply.maps.util.sanitizedUserMessage
import com.remaply.maps.util.toUserMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserFacingErrorTest {
    @Test
    fun keepsShortHumanSentences() {
        assertEquals("Invalid login credentials", sanitizedUserMessage("Invalid login credentials"))
    }

    @Test
    fun dropsPayloadsAndUrls() {
        assertNull(sanitizedUserMessage("""{"code":"PGRST116"}"""))
        assertNull(sanitizedUserMessage("Failed to reach https://abc.supabase.co/auth/v1/user"))
    }

    @Test
    fun classifiesTimeoutsBeforeReadingTheMessage() {
        val e = Exception("Socket timeout has expired [url=https://abc.supabase.co/auth/v1/user]")
        assertEquals(ErrorCopy.Timeout, e.toUserMessage())
    }
}

