package com.example.siri

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log

class MessageManager(private val context: Context) {

    fun sendSms(phoneNumber: String, message: String) {
        try {
            val smsManager: SmsManager = context.getSystemService(SmsManager::class.java)
            smsManager.sendTextMessage(phoneNumber, null, message, null, null)
        } catch (e: Exception) {
            Log.e("MessageManager", "Error sending SMS", e)
        }
    }

    fun sendWhatsApp(phoneNumber: String, message: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            val url = "https://api.whatsapp.com/send?phone=$phoneNumber&text=${Uri.encode(message)}"
            intent.setPackage("com.whatsapp")
            intent.data = Uri.parse(url)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("MessageManager", "WhatsApp not installed or error", e)
        }
    }

    fun makeCall(phoneNumber: String) {
        try {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("MessageManager", "Error making call", e)
        }
    }

    fun getContactNumber(name: String): String? {
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$name%")
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            selection,
            selectionArgs,
            null
        )
        
        var number: String? = null
        if (cursor != null && cursor.moveToFirst()) {
            number = cursor.getString(0)
            cursor.close()
        }
        return number
    }

    fun readLastSms(): String {
        return try {
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.Inbox.ADDRESS, Telephony.Sms.Inbox.BODY),
                null, null, Telephony.Sms.Inbox.DEFAULT_SORT_ORDER + " LIMIT 1"
            )
            
            var result = "No messages found."
            if (cursor != null && cursor.moveToFirst()) {
                val address = cursor.getString(0)
                val body = cursor.getString(1)
                result = "Last message from $address says: $body"
                cursor.close()
            }
            result
        } catch (e: Exception) {
            Log.e("MessageManager", "Error reading SMS", e)
            "I couldn't read your messages. Please check permissions."
        }
    }
}
