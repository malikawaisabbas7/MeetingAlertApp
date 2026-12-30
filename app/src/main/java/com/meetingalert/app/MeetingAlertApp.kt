package com.meetingalert.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.sync.DataRetentionWorker
import com.meetingalert.app.notifications.AlertNotificationManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MeetingAlertApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var alertNotificationManager: AlertNotificationManager

    @Inject
    lateinit var firebaseAvailability: FirebaseAvailability

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        firebaseAvailability.ensureEmulatorConfigured()
        alertNotificationManager.createChannels()
        DataRetentionWorker.schedule(this)
    }
}
