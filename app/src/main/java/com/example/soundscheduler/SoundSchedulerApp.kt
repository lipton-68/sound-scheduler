package com.example.soundscheduler

import android.app.Application
import com.example.soundscheduler.data.RuleRepository
import com.example.soundscheduler.service.NotificationHelper

class SoundSchedulerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RuleRepository.ensureInitialized(this)
        NotificationHelper.ensureChannels(this)
    }
}
