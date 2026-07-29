package com.harut.calorytrack.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptTemplatesTest {
    @Test
    fun promptUsesCompactNonRedundantOutputContract() {
        assertTrue(CALORY_TRACK_LLM_PROMPT.contains("at most 4 short lines"))
        assertTrue(CALORY_TRACK_LLM_PROMPT.contains("\"confidence\": 0.0"))
        assertFalse(CALORY_TRACK_LLM_PROMPT.contains("Nutritional Table"))
        assertFalse(CALORY_TRACK_LLM_PROMPT.contains("\"day_totals\""))
        assertFalse(CALORY_TRACK_LLM_PROMPT.contains("\"totals\""))
        assertFalse(CALORY_TRACK_LLM_PROMPT.contains("\"notes\""))
        assertTrue(CALORY_TRACK_LLM_PROMPT.length < 4_500)
    }
}
