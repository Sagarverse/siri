package com.example.siri

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskManager(context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val taskDao = db.taskDao()
    private val noteDao = db.noteDao()
    private val scope = CoroutineScope(Dispatchers.IO)

    fun addTask(title: String) {
        scope.launch {
            taskDao.insertTask(Task(title = title, description = null, timestamp = System.currentTimeMillis()))
        }
    }

    fun addNote(content: String) {
        scope.launch {
            noteDao.insertNote(Note(content = content, timestamp = System.currentTimeMillis()))
        }
    }

    suspend fun getAllTasks(): List<Task> = taskDao.getAllTasks()
    
    suspend fun getAllNotes(): List<Note> = noteDao.getAllNotes()
}
