package com.example.siri

import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.serialization.json.Json

class AIManager(apiKey: String, private val assistantName: String) {

    private val json = Json { 
        ignoreUnknownKeys = true 
        coerceInputValues = true
        isLenient = true
    }
    
    private val generativeModel = GenerativeModel(
        modelName = "gemini-1.5-flash",
        apiKey = apiKey
    )

    private val chat = generativeModel.startChat(
        history = listOf(
            content(role = "user") { text("You are \"$assistantName\", an elite Android personal assistant. You are proactive, polite, and extremely helpful.") },
            content(role = "model") { text("Understood. I am $assistantName. I will respond strictly in JSON format for actions and provide natural spoken responses.") }
        )
    )

    private val systemInstruction = """
        Respond ONLY in a raw JSON object. Do not include markdown formatting or extra text.
        Structure:
        {
          "action": "send_sms | read_sms | open_app | search_web | play_music | set_reminder | start_timer | add_note | control_device | navigation | calendar | make_call | whatsapp_message | chat",
          "parameters": { 
            "recipient": "", "message": "", "app": "", "query": "", "time": "", 
            "seconds": "", "target": "", "value": "", "location": "", "title": "", "number": "" 
          },
          "response_text": "Spoken response"
        }
        
        Guidelines:
        - control_device: target (wifi|bluetooth|volume|speaker|screen|flashlight|brightness|dnd), value (on|off|up|down|max|min).
        - chat: default action for general questions.
        - Ensure all values in 'parameters' are strings.
    """.trimIndent()

    suspend fun getResponse(userInput: String): AiResponse {
        return try {
            val response = chat.sendMessage(
                content {
                    text("$systemInstruction\n\nUser query: $userInput")
                }
            )
            val responseText = response.text?.trim() ?: throw Exception("Empty response from AI")
            
            // Extract JSON from potential markdown or text wrappers
            val jsonPattern = Regex("\\{.*\\}", RegexOption.DOT_MATCHES_ALL)
            val match = jsonPattern.find(responseText)
            val cleanJson = match?.value ?: responseText
            
            Log.d("AIManager", "Cleaned JSON: $cleanJson")
            json.decodeFromString<AiResponse>(cleanJson)
        } catch (e: Exception) {
            Log.e("AIManager", "Critical AI Parsing Error", e)
            AiResponse("chat", emptyMap(), "I'm sorry, I couldn't process that. Could you try rephrasing?")
        }
    }
}
