package com.example.siri

import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.serialization.json.Json
import android.util.Log

class AIManager(apiKey: String, private val assistantName: String) {

    private val json = Json { ignoreUnknownKeys = true }
    
    private val generativeModel = GenerativeModel(
        modelName = "gemini-1.5-flash",
        apiKey = apiKey
    )

    private val chat = generativeModel.startChat(
        history = listOf(
            content(role = "user") { text("You are \"$assistantName\", a highly capable and friendly Android personal assistant. You are an 'Asuper Assistant' designed to be proactive and helpful.") },
            content(role = "model") { text("Understood. I am $assistantName, your super assistant. I will respond in the requested JSON format and provide proactive productivity suggestions.") }
        )
    )

    private val systemInstruction = """
        Respond ONLY in JSON format:
        {
          "action": "send_sms | open_app | search_web | play_music | set_reminder | add_note | control_device | chat",
          "parameters": { "recipient": "", "message": "", "app": "", "query": "", "time": "", "target": "", "value": "" },
          "response_text": "Natural spoken response"
        }
        
        Actions:
        - send_sms: requires 'recipient' (number) and 'message'.
        - open_app: requires 'app' (e.g., 'camera', 'maps').
        - search_web: requires 'query'.
        - play_music: requires 'query' for YouTube.
        - set_reminder: requires 'message' and 'time' (HH:mm).
        - add_note: requires 'message'.
        - control_device: requires 'target' (wifi|bluetooth|volume|speaker|call_hold) and 'value' (on|off|up|down).
        - chat: for general conversation and productivity suggestions.
        
        Device Control Capabilities:
        - Use 'target': 'speaker' and 'value': 'on'/'off' for speakerphone.
        - Use 'target': 'call_hold' and 'value': 'on'/'off' to manage call state.
        
        Style: Polite, enthusiastic, human-like.
    """.trimIndent()

    suspend fun getResponse(userInput: String): AiResponse {
        return try {
            val response = chat.sendMessage(
                content {
                    text("$systemInstruction\n\nUser: $userInput")
                }
            )
            val jsonString = response.text?.trim() ?: throw Exception("Empty response")
            val cleanJson = if (jsonString.contains("```json")) {
                jsonString.substringAfter("```json").substringBeforeLast("```").trim()
            } else if (jsonString.contains("```")) {
                jsonString.substringAfter("```").substringBeforeLast("```").trim()
            } else {
                jsonString
            }
            
            json.decodeFromString<AiResponse>(cleanJson)
        } catch (e: Exception) {
            Log.e("AIManager", "Error getting AI response", e)
            AiResponse("chat", emptyMap(), "I'm sorry, I'm having a bit of trouble connecting to my brain. Could you repeat that?")
        }
    }
}
