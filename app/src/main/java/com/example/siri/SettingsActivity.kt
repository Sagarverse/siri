package com.example.siri

import android.content.Context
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
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        binding.etAssistantName.setText(prefs.getString("assistant_name", "Nova"))
        binding.etApiKey.setText(prefs.getString("gemini_api_key", ""))
    }

    private fun saveSettings() {
        val name = binding.etAssistantName.text.toString().trim()
        val apiKey = binding.etApiKey.text.toString().trim()

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
            return
        }

        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE).edit()
        prefs.putString("assistant_name", name)
        prefs.putString("gemini_api_key", apiKey)
        prefs.apply()

        Toast.makeText(this, "Settings Saved!", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
