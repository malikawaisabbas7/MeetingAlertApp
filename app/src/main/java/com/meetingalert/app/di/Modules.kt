package com.meetingalert.app.di

import android.content.Context
import androidx.room.Room
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.messaging.FirebaseMessaging
import com.meetingalert.app.core.common.DefaultDispatcherProvider
import com.meetingalert.app.core.common.DispatcherProvider
import com.meetingalert.app.data.local.dao.AlertSettingsDao
import com.meetingalert.app.data.local.dao.DeviceDao
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.dao.UserProfileDao
import com.meetingalert.app.data.local.database.MeetingAlertDatabase
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.repository.AlertSettingsRepositoryImpl
import com.meetingalert.app.data.repository.AuthRepositoryImpl
import com.meetingalert.app.data.repository.DeviceRepositoryImpl
import com.meetingalert.app.data.repository.MeetingProfileRepositoryImpl
import com.meetingalert.app.data.repository.MeetingSessionRepositoryImpl
import com.meetingalert.app.data.repository.MentionEventRepositoryImpl
import com.meetingalert.app.data.repository.PreferencesRepositoryImpl
import com.meetingalert.app.data.repository.UserProfileRepositoryImpl
import com.meetingalert.app.domain.detection.CaptionDetectionEngine
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.DeviceRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.repository.PreferencesRepository
import com.meetingalert.app.domain.repository.UserProfileRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideCaptionDetectionEngine(): CaptionDetectionEngine = CaptionDetectionEngine()
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MeetingAlertDatabase {
        return Room.databaseBuilder(
            context,
            MeetingAlertDatabase::class.java,
            MeetingAlertDatabase.DATABASE_NAME
        )
            .addMigrations(
                MeetingAlertDatabase.MIGRATION_1_2,
                MeetingAlertDatabase.MIGRATION_2_3
            )
            .build()
    }

    @Provides
    fun provideUserProfileDao(db: MeetingAlertDatabase): UserProfileDao = db.userProfileDao()

    @Provides
    fun provideMeetingProfileDao(db: MeetingAlertDatabase): MeetingProfileDao = db.meetingProfileDao()

    @Provides
    fun provideKeywordDao(db: MeetingAlertDatabase): KeywordDao = db.keywordDao()

    @Provides
    fun provideMeetingSessionDao(db: MeetingAlertDatabase): MeetingSessionDao = db.meetingSessionDao()

    @Provides
    fun provideMentionEventDao(db: MeetingAlertDatabase): MentionEventDao = db.mentionEventDao()

    @Provides
    fun provideAlertSettingsDao(db: MeetingAlertDatabase): AlertSettingsDao = db.alertSettingsDao()

    @Provides
    fun provideDeviceDao(db: MeetingAlertDatabase): DeviceDao = db.deviceDao()

    @Provides
    fun providePendingSyncDao(db: MeetingAlertDatabase): PendingSyncDao = db.pendingSyncDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserProfileRepository(impl: UserProfileRepositoryImpl): UserProfileRepository

    @Binds
    @Singleton
    abstract fun bindMeetingProfileRepository(impl: MeetingProfileRepositoryImpl): MeetingProfileRepository

    @Binds
    @Singleton
    abstract fun bindMeetingSessionRepository(impl: MeetingSessionRepositoryImpl): MeetingSessionRepository

    @Binds
    @Singleton
    abstract fun bindMentionEventRepository(impl: MentionEventRepositoryImpl): MentionEventRepository

    @Binds
    @Singleton
    abstract fun bindAlertSettingsRepository(impl: AlertSettingsRepositoryImpl): AlertSettingsRepository

    @Binds
    @Singleton
    abstract fun bindDeviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(impl: PreferencesRepositoryImpl): PreferencesRepository
}

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
    @Provides
    fun provideFirebaseAuth(availability: FirebaseAvailability): FirebaseAuth? =
        availability.authOrNull()

    @Provides
    fun provideFirebaseFirestore(availability: FirebaseAvailability): FirebaseFirestore? =
        availability.firestoreOrNull()

    @Provides
    fun provideFirebaseMessaging(availability: FirebaseAvailability): FirebaseMessaging? =
        availability.messagingOrNull()

    @Provides
    fun provideFirebaseFunctions(availability: FirebaseAvailability): FirebaseFunctions? =
        availability.functionsOrNull()
}
