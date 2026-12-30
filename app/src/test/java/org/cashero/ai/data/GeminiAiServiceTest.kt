package org.cashero.ai.data

import org.cashero.ai.domain.ExpenseCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiAiServiceTest {

    private val service = GeminiAiService()

    @Test
    fun parsesFlatEnvelopeWithoutAndWithAction() {
        val plain = """{"reply":"Your coffee budget is hanging in there!","hasAction":false}"""
        val res1 = service.parseEnvelope(plain, "gemini-3.5-flash-lite")
        assertEquals("Your coffee budget is hanging in there!", res1.replyText)
        assertNull(res1.pendingAction)
        assertEquals("gemini-3.5-flash-lite", res1.modelUsed)

        val withAction = """
            {
              "reply": "Tap Approve to log that latte.",
              "hasAction": true,
              "actionType": "expense",
              "amountMinor": 450,
              "description": "Latte",
              "category": "Food & Dining",
              "date": "2026-12-23"
            }
        """.trimIndent()
        val res2 = service.parseEnvelope(withAction, "gemini-3.5-flash-lite")
        assertNotNull(res2.pendingAction)
        assertEquals("expense", res2.pendingAction!!.type)
        assertEquals(450L, res2.pendingAction!!.amountMinor)
        assertEquals(ExpenseCategory.FOOD.label, res2.pendingAction!!.category)
    }

    @Test
    fun routesSimpleVsComplexPromptsAppropriately() {
        assertFalse(service.isComplexPrompt("Hi"))
        assertFalse(service.isComplexPrompt("coffee 4.50"))
        assertTrue(service.isComplexPrompt("Compare snowball vs avalanche debt payoff strategy"))
        assertTrue(service.isComplexPrompt("Estimate my quarterly tax reserve"))
    }

    @Test
    fun detectsMaxTokensErrorsInExceptionChain() {
        assertTrue(isMaxTokensError(IllegalStateException("MAX_TOKENS: truncated JSON response.")))
        assertTrue(isMaxTokensError(RuntimeException("outer", IllegalStateException("Stopped due to max tokens"))))
        assertFalse(isMaxTokensError(IllegalStateException("Network unavailable")))
        assertFalse(isMaxTokensError(null))
    }
}
