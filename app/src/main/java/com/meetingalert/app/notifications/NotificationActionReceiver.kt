package com.meetingalert.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.meetingalert.app.domain.usecase.AcknowledgeMentionUseCase
import com.meetingalert.app.domain.usecase.DismissMentionUseCase
import com.meetingalert.app.domain.usecase.SnoozeMentionUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject lateinit var acknowledgeMention: AcknowledgeMentionUseCase
    @Inject lateinit var snoozeMention: SnoozeMentionUseCase
    @Inject lateinit var dismissMention: DismissMentionUseCase
    @Inject lateinit var notificationManager: AlertNotificationManager
    @Inject lateinit var repetitionScheduler: AlertRepetitionScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getStringExtra(AlertNotificationManager.EXTRA_EVENT_ID) ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    AlertNotificationManager.ACTION_ACKNOWLEDGE -> {
                        acknowledgeMention(eventId)
                        repetitionScheduler.cancelRepetitions(eventId)
                        notificationManager.cancelAlertNotification(eventId)
                    }
                    AlertNotificationManager.ACTION_SNOOZE -> {
                        snoozeMention(eventId, snoozeMinutes = 2)
                        repetitionScheduler.scheduleNextRepetition(eventId, 120)
                        notificationManager.cancelAlertNotification(eventId)
                    }
                    AlertNotificationManager.ACTION_DISMISS -> {
                        dismissMention(eventId)
                        repetitionScheduler.cancelRepetitions(eventId)
                        notificationManager.cancelAlertNotification(eventId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
