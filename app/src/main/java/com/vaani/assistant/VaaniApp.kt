package com.vaani.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.vaani.assistant.data.storage.ActionTraceStore
import com.vaani.assistant.data.storage.AppPreferences
import com.vaani.assistant.data.storage.ChatStore
import com.vaani.assistant.data.storage.MemoryStore
import com.vaani.assistant.data.storage.NotesStore
import com.vaani.assistant.tools.MorningBriefProvider
import com.vaani.assistant.tools.PhoneToolExecutor

class VaaniApp : Application() {

    lateinit var preferences: AppPreferences
        private set
    lateinit var chatStore: ChatStore
        private set
    lateinit var notesStore: NotesStore
        private set
    lateinit var memoryStore: MemoryStore
        private set
    lateinit var actionTraceStore: ActionTraceStore
        private set
    lateinit var morningBriefProvider: MorningBriefProvider
        private set
    lateinit var toolExecutor: PhoneToolExecutor
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        com.vaani.assistant.ui.theme.VaaniColors.applyTheme(preferences.appTheme)
        chatStore = ChatStore(this)
        notesStore = NotesStore(this)
        memoryStore = MemoryStore(this)
        actionTraceStore = ActionTraceStore(this)
        morningBriefProvider = MorningBriefProvider(this, preferences)
        toolExecutor = PhoneToolExecutor(this, notesStore, memoryStore, preferences)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val bubbleChannel = NotificationChannel(
                CHANNEL_BUBBLE,
                getString(R.string.bubble_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.bubble_channel_desc)
                setShowBadge(false)
            }

            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.reminder_channel_desc)
                enableVibration(true)
            }

            nm.createNotificationChannel(bubbleChannel)
            nm.createNotificationChannel(reminderChannel)
        }
    }

    companion object {
        const val CHANNEL_BUBBLE = "vaani_bubble_channel"
        const val CHANNEL_REMINDERS = "vaani_reminders_channel"
    }
}
