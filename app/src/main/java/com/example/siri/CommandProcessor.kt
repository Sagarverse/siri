package com.example.siri

import android.content.Context
import android.util.Log

class CommandProcessor(private val context: Context) {

    private val systemManager = SystemManager(context)
    private val messageManager = MessageManager(context)
    private val mediaManager = MediaManager(context)
    private val taskManager = TaskManager(context)

    fun processCommand(response: AiResponse, onResponseText: ((String) -> Unit)? = null) {
        Log.d("CommandProcessor", "Processing action: ${response.action} with params: ${response.parameters}")
        
        when (response.action) {
            "send_sms" -> {
                val recipient = response.parameters["recipient"] ?: ""
                val message = response.parameters["message"] ?: ""
                if (recipient.isNotEmpty() && message.isNotEmpty()) {
                    messageManager.sendSms(recipient, message)
                }
            }
            "read_sms" -> {
                val lastSms = messageManager.readLastSms()
                onResponseText?.invoke(lastSms)
            }
            "make_call" -> {
                val number = response.parameters["number"] ?: ""
                if (number.isNotEmpty()) {
                    messageManager.makeCall(number)
                }
            }
            "whatsapp_message" -> {
                val number = response.parameters["number"] ?: ""
                val message = response.parameters["message"] ?: ""
                if (number.isNotEmpty()) {
                    messageManager.sendWhatsApp(number, message)
                }
            }
            "open_app" -> {
                val appName = response.parameters["app"] ?: ""
                if (appName.isNotEmpty()) {
                    systemManager.openApp(appName)
                }
            }
            "search_web" -> {
                val query = response.parameters["query"] ?: ""
                if (query.isNotEmpty()) {
                    mediaManager.searchWeb(query)
                }
            }
            "play_music" -> {
                val query = response.parameters["query"] ?: ""
                if (query.isNotEmpty()) {
                    mediaManager.playOnYouTube(query)
                }
            }
            "set_reminder" -> {
                val message = response.parameters["message"] ?: ""
                val time = response.parameters["time"] ?: "" // Expecting HH:mm
                if (message.isNotEmpty() && time.contains(":")) {
                    val parts = time.split(":")
                    val hour = parts[0].toIntOrNull() ?: 12
                    val minute = parts[1].toIntOrNull() ?: 0
                    systemManager.setAlarm(message, hour, minute)
                    taskManager.addTask("Reminder: $message at $time")
                }
            }
            "start_timer" -> {
                val seconds = response.parameters["seconds"]?.toIntOrNull() ?: 0
                val message = response.parameters["message"] ?: "Timer"
                if (seconds > 0) {
                    systemManager.startTimer(message, seconds)
                }
            }
            "add_note" -> {
                val message = response.parameters["message"] ?: ""
                if (message.isNotEmpty()) {
                    taskManager.addNote(message)
                }
            }
            "control_device" -> {
                val target = response.parameters["target"] ?: ""
                val value = response.parameters["value"] ?: ""
                if (target.isNotEmpty() && value.isNotEmpty()) {
                    systemManager.controlDevice(target, value)
                }
            }
            "navigation" -> {
                val location = response.parameters["location"] ?: ""
                if (location.isNotEmpty()) {
                    systemManager.openMap(location)
                }
            }
            "calendar" -> {
                val title = response.parameters["title"] ?: "New Event"
                // Simplified calendar event logic
                systemManager.addCalendarEvent(title, System.currentTimeMillis())
            }
            "chat" -> {
                // No specific action, just conversation
            }
            else -> {
                Log.w("CommandProcessor", "Unknown action: ${response.action}")
            }
        }
    }
}
