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
          "action": "send_sms | read_sms | open_app | search_web | play_music | set_reminder | start_timer | add_note | control_device | navigation | calendar | make_call | whatsapp_message | chat",
          "parameters": { "recipient": "", "message": "", "app": "", "query": "", "time": "", "seconds": "", "target": "", "value": "", "location": "", "title": "", "number": "" },
          "response_text": "Natural spoken response"
        }
        
        Actions:
        - send_sms: requires 'recipient' (number) and 'message'.
        - read_sms: reads last message.
        - open_app: requires 'app' name.
        - search_web: requires 'query'.
        - play_music: requires 'query' for YouTube or control actions (play/pause/next).
        - set_reminder: requires 'message' and 'time' (HH:mm).
        - start_timer: requires 'seconds' and 'message'.
        - add_note: requires 'message'.
        - control_device: target (wifi|bluetooth|volume|speaker|screen|flashlight|brightness|dnd), value (on|off|up|down|max|min).
        - navigation: requires 'location'.
        - calendar: requires 'title'.
        - make_call: requires 'number'.
        - whatsapp_message: requires 'number' and 'message'.
        - chat: general conversation.
        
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
