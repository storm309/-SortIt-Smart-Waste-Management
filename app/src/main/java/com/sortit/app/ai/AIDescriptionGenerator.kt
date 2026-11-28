package com.sortit.app.ai

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.sortit.app.BuildConfig
import com.sortit.app.data.models.IssueType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class AIDescriptionGenerator {

    companion object {
        private const val TAG = "AIDescriptionGenerator"
    }

    private val model = GenerativeModel(
        modelName = "gemini-2.5-flash",
        apiKey = ""
    )

    suspend fun generateDescription(
        rawDescription: String,
        issueType: IssueType,
        location: String
    ): String = withContext(Dispatchers.IO) {
        try {
            val prompt = """
                Convert this into a formal municipal complaint:
                
                Issue: ${issueType.name.replace("_", " ")}
                Location: $location
                Details: $rawDescription
                
                Keep it under 3 sentences.
            """.trimIndent()

            val response = withTimeoutOrNull(10000L) {
                model.generateContent(prompt)
            }

            val result = response?.text?.trim()

            if (result.isNullOrEmpty()) {
                "Formal Incident Report [${issueType.name.replace("_", " ")}]: Reported at $location. ${rawDescription.ifBlank { "Issue requires immediate inspection and resolution." }}"
            } else {
                result
            }

        } catch (e: Exception) {
            Log.w(TAG, "Gemini AI generation fallback: ${e.message}")
            "Formal Incident Report [${issueType.name.replace("_", " ")}]: Reported at $location. ${rawDescription.ifBlank { "Issue requires immediate inspection and resolution." }}"
        }
    }
}