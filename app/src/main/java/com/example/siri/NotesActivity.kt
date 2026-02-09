package com.example.siri

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.siri.databinding.ActivityNotesBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class NotesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNotesBinding
    private lateinit var adapter: NotesAdapter
    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNotesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppDatabase.getDatabase(this)
        adapter = NotesAdapter()

        binding.rvNotes.layoutManager = LinearLayoutManager(this)
        binding.rvNotes.adapter = adapter

        binding.btnBack.setOnClickListener { finish() }

        loadNotes()
    }

    private fun loadNotes() {
        lifecycleScope.launch {
            val notes = db.noteDao().getAllNotes()
            if (notes.isEmpty()) {
                binding.tvNoNotes.visibility = View.VISIBLE
                binding.rvNotes.visibility = View.GONE
            } else {
                binding.tvNoNotes.visibility = View.GONE
                binding.rvNotes.visibility = View.VISIBLE
                adapter.submitList(notes)
            }
        }
    }
}

class NotesAdapter : RecyclerView.Adapter<NotesAdapter.ViewHolder>() {
    private var notes = listOf<Note>()
    private val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

    fun submitList(list: List<Note>) {
        notes = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(android.R.layout.simple_list_item_2, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val note = notes[position]
        holder.text1.text = note.content
        holder.text2.text = dateFormat.format(Date(note.timestamp))
        
        // Apply some styling to match the theme
        holder.text1.setTextColor(holder.itemView.context.getColor(R.color.text_primary))
        holder.text2.setTextColor(holder.itemView.context.getColor(R.color.text_secondary))
    }

    override fun getItemCount() = notes.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text1: TextView = view.findViewById(android.R.id.text1)
        val text2: TextView = view.findViewById(android.R.id.text2)
    }
}
