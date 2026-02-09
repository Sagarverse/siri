package com.example.siri

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.siri.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Settings"

        loadSettings()

        binding.btnSave.setOnClickListener {
            saveSettings()
        }

        binding.btnDeviceAdmin.setOnClickListener {
            checkDeviceAdmin()
        }
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        binding.etAssistantName.setText(prefs.getString("assistant_name", "Nova"))
        binding.etWakeWord.setText(prefs.getString("wake_word", "Hey Nova"))
        binding.etApiKey.setText(prefs.getString("gemini_api_key", ""))
        binding.sliderSpeechRate.value = prefs.getFloat("speech_rate", 0.9f)
    }

    private fun saveSettings() {
        val name = binding.etAssistantName.text.toString().trim()
        val wakeWord = binding.etWakeWord.text.toString().trim()
        val apiKey = binding.etApiKey.text.toString().trim()
        val speechRate = binding.sliderSpeechRate.value

        if (name.isEmpty() || wakeWord.isEmpty()) {
            Toast.makeText(this, "Name and Wake Word cannot be empty", Toast.LENGTH_SHORT).show()
            return
        }

        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE).edit()
        prefs.putString("assistant_name", name)
        prefs.putString("wake_word", wakeWord)
        prefs.putString("gemini_api_key", apiKey)
        prefs.putFloat("speech_rate", speechRate)
        prefs.apply()

        Toast.makeText(this, "Settings Saved! Restarting service...", Toast.LENGTH_SHORT).show()
        
        // Restart background service to apply new wake word
        val serviceIntent = Intent(this, WakeWordService::class.java)
        stopService(serviceIntent)
        startService(serviceIntent)
        
        finish()
    }

    private fun checkDeviceAdmin() {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(this, AppDeviceAdminReceiver::class.java)
        if (!dpm.isAdminActive(adminComponent)) {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Nova needs this to lock your screen on command.")
            }
            startActivity(intent)
        } else {
            Toast.makeText(this, "Device Admin is already active", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
