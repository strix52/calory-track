package com.harut.calorytrack.data

import com.harut.calorytrack.model.MealType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportParserTest {
    private val parser = ImportParser()

    @Test
    fun validImportParsesPreview() {
        val result = parser.parse(validJson)
        assertTrue(result is ImportResult.Success)
        val preview = (result as ImportResult.Success).preview
        assertEquals(2, preview.meal.items.size)
        assertEquals(300.0, preview.meal.calories, 0.01)
        assertEquals(22.0, preview.meal.proteinG, 0.01)
    }

    @Test
    fun malformedJsonReturnsError() {
        val result = parser.parse("{ nope")
        assertTrue(result is ImportResult.Error)
    }

    @Test
    fun missingProteinParsesAsNull() {
        val result = parser.parse(validJson.replace("\"protein_g\": 10,", ""))
        assertTrue(result is ImportResult.Success)
        val preview = (result as ImportResult.Success).preview
        assertEquals(null, preview.meal.items.first().proteinG)
    }

    @Test
    fun negativeCaloriesRejected() {
        val result = parser.parse(validJson.replace("\"calories\": 100", "\"calories\": -100"))
        assertTrue(result is ImportResult.Error)
        assertTrue((result as ImportResult.Error).message.contains("negative"))
    }

    @Test
    fun mismatchedTotalsWarnButParse() {
        val result = parser.parse(validJson.replace("\"calories\": 300", "\"calories\": 999"))
        assertTrue(result is ImportResult.Success)
        assertTrue((result as ImportResult.Success).preview.warnings.isNotEmpty())
    }

    @Test
    fun unsupportedSchemaVersionReturnsError() {
        val result = parser.parse(validJson.replace("\"schema_version\": 1", "\"schema_version\": 2"))
        assertTrue(result is ImportResult.Error)
        assertTrue((result as ImportResult.Error).message.contains("Unsupported schema_version"))
    }

    @Test
    fun invalidDateReturnsError() {
        val result = parser.parse(validJson.replace("\"date\": \"2026-05-19\"", "\"date\": \"19-05-2026\""))
        assertTrue(result is ImportResult.Error)
        assertTrue((result as ImportResult.Error).message.contains("Invalid date"))
    }

    @Test
    fun extraFieldsDoNotFail() {
        val withExtra = validJson.replace("\"meal_name\": \"Lunch\",", "\"meal_name\": \"Lunch\", \"extra\": { \"anything\": true },")
        val result = parser.parse(withExtra)
        assertTrue(result is ImportResult.Success)
    }

    @Test
    fun itemTotalsDrivePreviewTotals() {
        val result = parser.parse(validJson.replace("\"calories\": 300", "\"calories\": 999"))
        assertTrue(result is ImportResult.Success)
        assertEquals(300.0, (result as ImportResult.Success).preview.meal.calories, 0.01)
    }

    @Test
    fun parsesExtendedMacrosAndQuantity() {
        val json = validJson.replace(
            "\"name\": \"Dal\",\n      \"calories\": 100,",
            "\"name\": \"Dal\",\n      \"quantity\": \"1 bowl (~180ml)\",\n      \"calories\": 100,\n      \"sugar_g\": 3,\n      \"sodium_mg\": 420,"
        )
        val result = parser.parse(json)
        assertTrue(result is ImportResult.Success)
        val item = (result as ImportResult.Success).preview.meal.items.first()
        assertEquals(3.0, item.sugarG)
        assertEquals(420.0, item.sodiumMg)
        assertEquals("1 bowl (~180ml)", item.quantity)
    }

    @Test
    fun negativeSodiumRejected() {
        val json = validJson.replace("\"calories\": 100,", "\"calories\": 100,\n      \"sodium_mg\": -5,")
        val result = parser.parse(json)
        assertTrue(result is ImportResult.Error)
    }

    @Test
    fun parsesUsersBreakfastLunchPayload() {
        val result = parser.parse(usersTwoMealJson)
        assertTrue("Expected success, got $result", result is ImportResult.Success)
        val preview = (result as ImportResult.Success).preview
        assertEquals(2, preview.meals.size)
        assertEquals(MealType.BREAKFAST, preview.meals[0].mealType)
        assertEquals(MealType.LUNCH, preview.meals[1].mealType)
        assertEquals(906.0, preview.totalCalories, 1.0)
    }

    @Test
    fun dayTotalsMismatchWarnsForPromptedShape() {
        val mismatched = usersTwoMealJson.replace(
            "\"day_totals\": { \"calories\": 906.0, \"protein_g\": 85.1, \"carbs_g\": 45.7, \"fat_g\": 40.8, \"fiber_g\": 5.1 }",
            "\"day_totals\": { \"calories\": 1200.0, \"protein_g\": 40.0, \"carbs_g\": 45.7, \"fat_g\": 40.8, \"fiber_g\": 5.1 }"
        )

        val result = parser.parse(mismatched)

        assertTrue(result is ImportResult.Success)
        val warnings = (result as ImportResult.Success).preview.warnings.joinToString("\n")
        assertTrue(warnings.contains("Provided day calories"))
        assertTrue(warnings.contains("Provided day protein"))
    }

    @Test
    fun parsesMultiMealDayIntoSeparateMeals() {
        val result = parser.parse(multiMealJson)
        assertTrue(result is ImportResult.Success)
        val preview = (result as ImportResult.Success).preview
        assertEquals(2, preview.meals.size)
        assertEquals(MealType.BREAKFAST, preview.meals[0].mealType)
        assertEquals(MealType.LUNCH, preview.meals[1].mealType)
        // Day totals aggregate across all meals: 250 (eggs+toast) + 300 (dal+rice) = 550
        assertEquals(550.0, preview.totalCalories, 0.01)
        assertEquals(42.0, preview.totalProteinG, 0.01)
    }

    @Test
    fun multiMealEachGetsDistinctId() {
        val result = parser.parse(multiMealJson, id = 1000L)
        val preview = (result as ImportResult.Success).preview
        assertTrue(preview.meals[0].id != preview.meals[1].id)
    }

    @Test
    fun parsesAddedSugar() {
        val json = validJson.replace("\"protein_g\": 10,", "\"protein_g\": 10,\n      \"sugar_g\": 3,\n      \"added_sugar_g\": 1.5,")
        val result = parser.parse(json)
        assertTrue(result is ImportResult.Success)
        assertEquals(1.5, (result as ImportResult.Success).preview.meal.items.first().addedSugarG!!, 0.01)
    }

    @Test
    fun multiMealWithEmptyItemsRejected() {
        val bad = multiMealJson.replace(
            "\"name\": \"Boiled eggs\",\n          \"calories\": 150,\n          \"protein_g\": 12",
            "\"name\": \"\",\n          \"calories\": 150,\n          \"protein_g\": 12"
        )
        val result = parser.parse(bad)
        assertTrue(result is ImportResult.Error)
    }

    @Test
    fun parseFullMarkdownLlmOutputSuccess() {
        val markdownText = """
            Here is your daily meal summary breakdown:

            | Item | Calories | Protein |
            |---|---|---|
            | Dal | 100 | 10 |
            | Rice | 200 | 12 |

            Copy ONLY the JSON block below and paste it in your app:
            ```json
            $validJson
            ```
            Hope this helps!
        """.trimIndent()
        val result = parser.parse(markdownText)
        assertTrue(result is ImportResult.Success)
        val preview = (result as ImportResult.Success).preview
        assertEquals(2, preview.meal.items.size)
        assertEquals(300.0, preview.meal.calories, 0.01)
        assertEquals(22.0, preview.meal.proteinG, 0.01)
    }
}

private val usersTwoMealJson = """
{
  "schema_version": 1,
  "date": "2026-06-12",
  "meals": [
    {
      "meal_type": "breakfast",
      "meal_name": "Normal breakfast",
      "confidence": "medium",
      "items": [
        { "name": "Whole eggs, sunny-side up", "quantity": "2 large eggs", "calories": 143.0, "protein_g": 12.6, "carbs_g": 0.8, "fat_g": 9.5, "fiber_g": 0.0, "sugar_g": 0.4, "sodium_mg": 142.0, "confidence": 0.88, "notes": "x" },
        { "name": "Cooking oil absorbed", "quantity": "~0.25 tsp", "calories": 11.0, "protein_g": 0.0, "carbs_g": 0.0, "fat_g": 1.2, "fiber_g": 0.0, "sugar_g": 0.0, "sodium_mg": 0.0, "confidence": 0.7, "notes": "x" },
        { "name": "Chocolate whey protein", "quantity": "1 scoop", "calories": 144.0, "protein_g": 24.0, "carbs_g": 4.0, "fat_g": 2.0, "fiber_g": 0.5, "sugar_g": 1.5, "sodium_mg": 150.0, "confidence": 0.82, "notes": "x" },
        { "name": "Milk", "quantity": "120 ml", "calories": 84.0, "protein_g": 4.0, "carbs_g": 6.0, "fat_g": 4.8, "fiber_g": 0.0, "sugar_g": 6.0, "sodium_mg": 50.0, "confidence": 0.72, "notes": "x" },
        { "name": "Ground flaxseed", "quantity": "1 tbsp", "calories": 53.0, "protein_g": 1.8, "carbs_g": 2.9, "fat_g": 4.2, "fiber_g": 2.7, "sugar_g": 0.2, "sodium_mg": 3.0, "confidence": 0.82, "notes": "x" },
        { "name": "Cocoa and coffee", "quantity": "~1 tsp", "calories": 6.0, "protein_g": 0.4, "carbs_g": 1.2, "fat_g": 0.3, "fiber_g": 0.6, "sugar_g": 0.1, "sodium_mg": 1.0, "confidence": 0.7, "notes": "x" }
      ],
      "totals": { "calories": 441.0, "protein_g": 42.8, "carbs_g": 14.9, "fat_g": 22.0, "fiber_g": 3.8 },
      "assumptions": [ "a", "b" ],
      "review_questions": [ "q1", "q2" ]
    },
    {
      "meal_type": "lunch",
      "meal_name": "Protein custard batch",
      "confidence": "medium",
      "items": [
        { "name": "Whole eggs", "quantity": "2 large eggs", "calories": 143.0, "protein_g": 12.6, "carbs_g": 0.8, "fat_g": 9.5, "fiber_g": 0.0, "sugar_g": 0.4, "sodium_mg": 142.0, "confidence": 0.88, "notes": "x" },
        { "name": "Milk", "quantity": "150 ml", "calories": 116.0, "protein_g": 5.2, "carbs_g": 8.0, "fat_g": 6.8, "fiber_g": 0.0, "sugar_g": 8.0, "sodium_mg": 63.0, "confidence": 0.7, "notes": "x" },
        { "name": "Chocolate whey protein", "quantity": "1 scoop", "calories": 144.0, "protein_g": 24.0, "carbs_g": 5.0, "fat_g": 2.0, "fiber_g": 0.5, "sugar_g": 1.5, "sodium_mg": 150.0, "confidence": 0.82, "notes": "x" },
        { "name": "Honey", "quantity": "1.5 tsp", "calories": 33.0, "protein_g": 0.0, "carbs_g": 9.0, "fat_g": 0.0, "fiber_g": 0.0, "sugar_g": 9.0, "sodium_mg": 0.0, "confidence": 0.86, "notes": "x" },
        { "name": "Cornflour", "quantity": "1.5 tsp", "calories": 20.0, "protein_g": 0.0, "carbs_g": 6.0, "fat_g": 0.0, "fiber_g": 0.0, "sugar_g": 0.0, "sodium_mg": 0.0, "confidence": 0.78, "notes": "x" },
        { "name": "Cocoa powder", "quantity": "1 tsp", "calories": 9.0, "protein_g": 0.5, "carbs_g": 2.0, "fat_g": 0.5, "fiber_g": 0.8, "sugar_g": 0.1, "sodium_mg": 1.0, "confidence": 0.76, "notes": "x" }
      ],
      "totals": { "calories": 465.0, "protein_g": 42.3, "carbs_g": 30.8, "fat_g": 18.8, "fiber_g": 1.3 },
      "assumptions": [ "a", "b" ],
      "review_questions": [ "q1", "q2" ]
    }
  ],
  "day_totals": { "calories": 906.0, "protein_g": 85.1, "carbs_g": 45.7, "fat_g": 40.8, "fiber_g": 5.1 }
}
""".trimIndent()

private val multiMealJson = """
{
  "schema_version": 1,
  "date": "2026-06-12",
  "meals": [
    {
      "meal_type": "breakfast",
      "meal_name": "Breakfast",
      "items": [
        {
          "name": "Boiled eggs",
          "calories": 150,
          "protein_g": 12
        },
        {
          "name": "Toast",
          "calories": 100,
          "protein_g": 4
        }
      ]
    },
    {
      "meal_type": "lunch",
      "meal_name": "Lunch",
      "items": [
        {
          "name": "Dal",
          "calories": 100,
          "protein_g": 10
        },
        {
          "name": "Rice",
          "calories": 200,
          "protein_g": 16
        }
      ]
    }
  ]
}
""".trimIndent()

private val validJson = """
{
  "schema_version": 1,
  "date": "2026-05-19",
  "meal_type": "lunch",
  "meal_name": "Lunch",
  "items": [
    {
      "name": "Dal",
      "calories": 100,
      "protein_g": 10,
      "confidence": 0.8
    },
    {
      "name": "Rice",
      "calories": 200,
      "protein_g": 12
    }
  ],
  "totals": {
    "calories": 300,
    "protein_g": 22
  }
}
""".trimIndent()
