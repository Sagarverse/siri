package com.example.siri

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.siri.databinding.ActivityShortcutsBinding
import kotlinx.coroutines.launch

class ShortcutsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityShortcutsBinding
    private lateinit var adapter: ShortcutsAdapter
    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityShortcutsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppDatabase.getDatabase(this)
        adapter = ShortcutsAdapter { shortcut ->
            // On shortcut clicked, send it back to MainActivity
            intent.putExtra("EXECUTE_COMMAND", shortcut.command)
            setResult(RESULT_OK, intent)
            finish()
        }

        binding.rvShortcuts.layoutManager = LinearLayoutManager(this)
        binding.rvShortcuts.adapter = adapter

        binding.btnBack.setOnClickListener { finish() }
        binding.btnAddShortcut.setOnClickListener { showAddShortcutDialog() }

        loadShortcuts()
    }

    private fun loadShortcuts() {
        lifecycleScope.launch {
            val shortcuts = db.shortcutDao().getAllShortcuts()
            adapter.submitList(shortcuts)
        }
    }

    private fun showAddShortcutDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add_shortcut, null)
        val etLabel = view.findViewById<EditText>(R.id.etShortcutLabel)
        val etCommand = view.findViewById<EditText>(R.id.etShortcutCommand)

        AlertDialog.Builder(this)
            .setTitle("Add Shortcut")
            .setView(view)
            .setPositiveButton("Add") { _, _ ->
                val label = etLabel.text.toString()
                val command = etCommand.text.toString()
                if (label.isNotEmpty() && command.isNotEmpty()) {
                    lifecycleScope.launch {
                        db.shortcutDao().insertShortcut(Shortcut(label = label, command = command))
                        loadShortcuts()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

class ShortcutsAdapter(private val onClick: (Shortcut) -> Unit) : RecyclerView.Adapter<ShortcutsAdapter.ViewHolder>() {
    private var shortcuts = listOf<Shortcut>()

    fun submitList(list: List<Shortcut>) {
        shortcuts = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val shortcut = shortcuts[position]
        holder.text1.text = shortcut.label
        holder.text2.text = shortcut.command
        holder.itemView.setOnClickListener { onClick(shortcut) }
    }

    override fun getItemCount() = shortcuts.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text1: TextView = view.findViewById(android.R.id.text1)
        val text2: TextView = view.findViewById(android.R.id.text2)
    }
}
