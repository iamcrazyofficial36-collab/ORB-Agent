package com.orb.agent

import org.json.JSONArray
import org.json.JSONObject

data class PlanStep(
    val number: Int,
    val instruction: String,
    val requiresConfirmation: Boolean
)

data class TaskPlan(
    val summary: String,
    val steps: List<PlanStep>
)

object Planner {

    private val confirmationWords = Regex(
        "\\b(call|dial|send|delete|remove|pay|purchase|buy|order|install|uninstall|transfer|subscribe|logout|log out|sign out)\\b",
        RegexOption.IGNORE_CASE
    )

    suspend fun create(
        store: Store,
        request: String
    ): TaskPlan {
        require(store.apiKey.isNotBlank()) {
            "Pehle ORB mein Groq API key add karo."
        }

        require(request.isNotBlank()) {
            "Task khaali nahi ho sakta."
        }

        val messages = JSONArray()

        messages.put(
            JSONObject()
                .put("role", "system")
                .put(
                    "content",
                    """
                    You are ORB Task Planner.
                    Convert the user's phone task into a safe ordered plan.
                    Return ONLY valid JSON:
                    {
                      "summary": "short task summary",
                      "steps": [
                        {
                          "instruction": "one clear step",
                          "requires_confirmation": false
                        }
                      ]
                    }

                    Rules:
                    - Maximum 8 steps.
                    - Do not claim that any action was executed.
                    - Do not invent contacts, apps or screen elements.
                    - Mark calling, sending, deleting, payment,
                      purchasing and other irreversible actions
                      as requiring confirmation.
                    - Never plan repeated calls or repeated messages.
                    - Ask for clarification when essential information
                      is missing.
                    - Keep instructions short.
                    """.trimIndent()
                )
        )

        messages.put(
            JSONObject()
                .put("role", "user")
                .put("content", request)
        )

        val response = Groq.agentChat(
            store.apiKey,
            store.model,
            messages
        )

        val clean = response
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val json = JSONObject(clean)
        val array = json.optJSONArray("steps")
            ?: throw IllegalStateException("Planner response mein steps nahi mile.")

        val steps = ArrayList<PlanStep>()

        for (i in 0 until minOf(array.length(), 8)) {
            val item = array.optJSONObject(i) ?: continue
            val instruction = item.optString("instruction").trim()

            if (instruction.isEmpty()) continue

            val confirmation =
                item.optBoolean("requires_confirmation", false) ||
                confirmationWords.containsMatchIn(instruction)

            steps.add(
                PlanStep(
                    number = steps.size + 1,
                    instruction = instruction,
                    requiresConfirmation = confirmation
                )
            )
        }

        if (steps.isEmpty()) {
            throw IllegalStateException("Planner koi valid step nahi bana saka.")
        }

        return TaskPlan(
            summary = json.optString("summary", "ORB task plan"),
            steps = steps
        )
    }
}
