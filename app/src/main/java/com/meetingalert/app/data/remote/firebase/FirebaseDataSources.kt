package com.meetingalert.app.data.remote.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.messaging.FirebaseMessaging
import com.meetingalert.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

object FirebaseEmulatorConfig {
    const val AUTH_PORT = 9099
    const val FIRESTORE_PORT = 8080
    const val FUNCTIONS_PORT = 5001

    fun shouldUseEmulator(
        isDebug: Boolean,
        flavor: String,
        requested: Boolean,
        host: String
    ): Boolean = isDebug && flavor == "staging" && requested && host.isNotBlank()
}

sealed interface SyncPushResult {
    data object Success : SyncPushResult
    data class TransientFailure(val code: String, val message: String) : SyncPushResult
    data class AuthFailure(val message: String) : SyncPushResult
    data class PermissionFailure(val message: String) : SyncPushResult
    data class MalformedPayload(val message: String) : SyncPushResult
}

@Singleton
class FirebaseAvailability @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val emulatorConfigured = AtomicBoolean(false)

    val isConfigured: Boolean by lazy {
        FirebaseApp.getApps(context).isNotEmpty()
    }

    val isUsingEmulator: Boolean
        get() = FirebaseEmulatorConfig.shouldUseEmulator(
            isDebug = BuildConfig.DEBUG,
            flavor = BuildConfig.FLAVOR,
            requested = BuildConfig.USE_FIREBASE_EMULATOR,
            host = BuildConfig.FIREBASE_EMULATOR_HOST
        )

    /**
     * Configures Auth, Firestore, and Functions emulator connections exactly once
     * before any Firebase operation, listener registration, or repository call.
     */
    fun ensureEmulatorConfigured() {
        if (!isConfigured || !isUsingEmulator) return
        if (emulatorConfigured.compareAndSet(false, true)) {
            val host = BuildConfig.FIREBASE_EMULATOR_HOST
            runCatching {
                FirebaseAuth.getInstance().useEmulator(host, FirebaseEmulatorConfig.AUTH_PORT)
            }
            runCatching {
                FirebaseFirestore.getInstance().useEmulator(host, FirebaseEmulatorConfig.FIRESTORE_PORT)
            }
            runCatching {
                FirebaseFunctions.getInstance().useEmulator(host, FirebaseEmulatorConfig.FUNCTIONS_PORT)
            }
        }
    }

    fun authOrNull(): FirebaseAuth? {
        if (!isConfigured) return null
        ensureEmulatorConfigured()
        return runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    fun firestoreOrNull(): FirebaseFirestore? {
        if (!isConfigured) return null
        ensureEmulatorConfigured()
        return runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }

    fun messagingOrNull(): FirebaseMessaging? =
        if (isConfigured) runCatching { FirebaseMessaging.getInstance() }.getOrNull() else null

    fun functionsOrNull(): FirebaseFunctions? {
        if (!isConfigured) return null
        ensureEmulatorConfigured()
        return runCatching { FirebaseFunctions.getInstance() }.getOrNull()
    }
}

@Singleton
class FirestoreSyncRemoteDataSource @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability
) {
    suspend fun pushPendingRecord(
        userId: String,
        entityType: String,
        entityId: String,
        operation: String,
        payloadJson: String
    ): SyncPushResult {
        if (userId.isBlank() || userId.startsWith("local_")) {
            return SyncPushResult.MalformedPayload("Invalid or local-dev userId: $userId")
        }
        val authUid = firebaseAvailability.authOrNull()?.currentUser?.uid
        if (authUid.isNullOrBlank()) {
            return SyncPushResult.AuthFailure("No authenticated Firebase user.")
        }
        if (authUid != userId) {
            return SyncPushResult.PermissionFailure("Authenticated UID does not match record owner.")
        }
        val db = firebaseAvailability.firestoreOrNull()
            ?: return SyncPushResult.TransientFailure("FIRESTORE_UNAVAILABLE", "Firestore is unavailable.")

        val json = try {
            JSONObject(payloadJson)
        } catch (e: JSONException) {
            return SyncPushResult.MalformedPayload("Invalid JSON payload: ${e.message}")
        }

        val docRef = when (entityType) {
            "USER_PROFILE" -> db.collection("users").document(userId)
            "MEETING_PROFILE" -> db.collection("users").document(userId)
                .collection("meetingProfiles").document(entityId)
            "KEYWORD" -> {
                val profileId = json.optString("profileId")
                if (profileId.isBlank()) {
                    return SyncPushResult.MalformedPayload("KEYWORD payload missing profileId")
                }
                db.collection("users").document(userId)
                    .collection("meetingProfiles").document(profileId)
                    .collection("keywords").document(entityId)
            }
            "MEETING_SESSION" -> db.collection("users").document(userId)
                .collection("meetingSessions").document(entityId)
            "MENTION_EVENT" -> db.collection("users").document(userId)
                .collection("mentionEvents").document(entityId)
            "ALERT_SETTINGS" -> db.collection("users").document(userId)
                .collection("alertSettings").document("default")
            "DEVICE" -> db.collection("users").document(userId)
                .collection("devices").document(entityId)
            else -> return SyncPushResult.MalformedPayload("Unknown entityType: $entityType")
        }

        return try {
            when (operation) {
                "DELETE" -> {
                    val map = jsonToMap(json).toMutableMap()
                    map["isDeleted"] = true
                    map.putIfAbsent("deletedAtEpochMs", System.currentTimeMillis())
                    map["serverUpdatedAt"] = FieldValue.serverTimestamp()
                    docRef.set(map, SetOptions.merge()).await()
                }
                "UPSERT" -> {
                    val map = jsonToMap(json).toMutableMap()
                    map["isDeleted"] = false
                    map["serverUpdatedAt"] = FieldValue.serverTimestamp()
                    docRef.set(map, SetOptions.merge()).await()
                }
                else -> return SyncPushResult.MalformedPayload("Unknown operation: $operation")
            }
            SyncPushResult.Success
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    SyncPushResult.AuthFailure(e.message ?: "Unauthenticated")
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    SyncPushResult.PermissionFailure(e.message ?: "Permission denied")
                FirebaseFirestoreException.Code.INVALID_ARGUMENT,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                    SyncPushResult.MalformedPayload(e.message ?: "Invalid Firestore argument")
                else ->
                    SyncPushResult.TransientFailure(e.code.name, e.message ?: "Transient Firestore error")
            }
        } catch (e: Exception) {
            SyncPushResult.TransientFailure("NETWORK_OR_UNKNOWN", e.message ?: "Sync error")
        }
    }

    /**
     * Best-effort token clear on the user's device document while the Firebase session is still authenticated.
     */
    suspend fun clearDeviceToken(userId: String, deviceId: String): Boolean {
        val db = firebaseAvailability.firestoreOrNull() ?: return false
        val authUid = firebaseAvailability.authOrNull()?.currentUser?.uid ?: return false
        if (authUid != userId) return false
        db.collection("users").document(userId)
            .collection("devices").document(deviceId)
            .set(
                mapOf(
                    "fcmToken" to null,
                    "isActiveSession" to false,
                    "lastActiveEpochMs" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
            .await()
        return true
    }

    private fun jsonToMap(json: JSONObject): Map<String, Any?> {
        val result = mutableMapOf<String, Any?>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.opt(key)
            result[key] = when (value) {
                null, JSONObject.NULL -> null
                is JSONObject -> jsonToMap(value)
                is JSONArray -> List(value.length()) { idx -> value.opt(idx) }
                else -> value
            }
        }
        return result
    }
}
