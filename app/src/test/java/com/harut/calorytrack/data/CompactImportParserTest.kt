package com.harut.calorytrack.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactImportParserTest {
    private val parser = ImportParser()

    @Test
    fun compactPromptShapeWithoutGeneratedTotalsParses() {
        val result = parser.parse(
            """
            2026-07-29 · Breakfast
            143 kcal · P 12.6g
            ```json
            {
              "schema_version": 1,
              "date": "2026-07-29",
              "meals": [{
                "meal_type": "breakfast",
                "meal_name": "Breakfast",
                "items": [{
                  "name": "Eggs",
                  "quantity": "2 large",
                  "calories": 143,
                  "protein_g": 12.6,
                  "carbs_g": 0.8,
                  "fat_g": 9.5,
                  "fiber_g": 0,
                  "sugar_g": 0.4,
                  "added_sugar_g": 0,
                  "sodium_mg": 142,
                  "confidence": 0.88
                }],
                "assumptions": [],
                "review_questions": []
              }]
            }
            ```
            """.trimIndent()
        )

        assertTrue(result is ImportResult.Success)
        val preview = (result as ImportResult.Success).preview
        assertEquals(143.0, preview.totalCalories, 0.01)
        assertEquals(12.6, preview.totalProteinG, 0.01)
        assertTrue(preview.warnings.isEmpty())
    }

    @Test
    fun confidenceAboveOneIsRejected() {
        val result = parser.parse(
            """
            {
              "schema_version": 1,
              "date": "2026-07-29",
              "meals": [{
                "meal_type": "breakfast",
                "items": [{
                  "name": "Eggs",
                  "calories": 143,
                  "confidence": 1.2
                }]
              }]
            }
            """.trimIndent()
        )

        assertTrue(result is ImportResult.Error)
        assertTrue((result as ImportResult.Error).message.contains("confidence must be between 0 and 1"))
    }
}
