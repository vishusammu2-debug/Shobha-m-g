package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ChatMessage
import com.example.model.EarnLedgerEntry
import com.example.model.EarnSummary
import com.example.model.PaymentReceipt
import com.example.model.PremiumEntitlement
import com.example.model.UserPreferences
import com.example.model.WithdrawalRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AetheronFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must sign in with Google before accessing Aetheron data.")

    private fun Throwable.unwrapAndLogIfNeeded(uid: String, op: OperationType, path: String) {
        val firestoreError = generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && this is CancellationException) throw this
        val exceptionToLog = firestoreError ?: (this as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    fun observePreferences(userId: String): Flow<UserPreferences> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val docRef = db.collection("users").document(uid)
            .collection("preferences").document(PREFS_DOC_ID)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserPreferences(userId = uid)
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun savePreferences(prefs: UserPreferences): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/$PREFS_DOC_ID"
        return try {
            val uid = requireUserId()
            val cleanLang = prefs.languageCode.trim().take(16).ifBlank { "en-IN" }
            val cleanVoice = prefs.selectedVoiceId.trim().take(128).ifBlank { "sovereign_sapphire" }
            val boundedRate = prefs.speechRate.coerceIn(0.5, 2.0)
            val boundedPitch = prefs.speechPitch.coerceIn(0.5, 2.0)

            val docRef = db.collection("users").document(uid)
                .collection("preferences").document(PREFS_DOC_ID)
            docPath = docRef.path

            val existingSnapshot = docRef.get().await()
            if (existingSnapshot.exists()) {
                docRef.update(
                    mapOf(
                        "languageCode" to cleanLang,
                        "selectedVoiceId" to cleanVoice,
                        "autoSpeakEnabled" to prefs.autoSpeakEnabled,
                        "wakePhraseEnabled" to prefs.wakePhraseEnabled,
                        "floatingBubbleEnabled" to prefs.floatingBubbleEnabled,
                        "surveyConsentGranted" to prefs.surveyConsentGranted,
                        "speechRate" to boundedRate,
                        "speechPitch" to boundedPitch,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "languageCode" to cleanLang,
                        "selectedVoiceId" to cleanVoice,
                        "autoSpeakEnabled" to prefs.autoSpeakEnabled,
                        "wakePhraseEnabled" to prefs.wakePhraseEnabled,
                        "floatingBubbleEnabled" to prefs.floatingBubbleEnabled,
                        "surveyConsentGranted" to prefs.surveyConsentGranted,
                        "speechRate" to boundedRate,
                        "speechPitch" to boundedPitch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeChatHistory(userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val colRef = db.collection("users").document(uid).collection("chats")
        val path = colRef.path
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun addChatMessage(
        role: String,
        text: String,
        languageCode: String,
        hasImageAttachment: Boolean = false,
        attachmentLabel: String? = null,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats"
        return try {
            val uid = requireUserId()
            val safeRole = if (role == "model") "model" else "user"
            val safeText = text.trim().take(16000)
            require(safeText.isNotEmpty()) { "Message text cannot be empty." }
            val safeLang = languageCode.trim().take(16).ifBlank { "en-IN" }

            val docRef = db.collection("users").document(uid).collection("chats").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "role" to safeRole,
                "text" to safeText,
                "languageCode" to safeLang,
                "hasImageAttachment" to hasImageAttachment,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val safeLabel = attachmentLabel?.trim()?.take(160)
            if (!safeLabel.isNullOrEmpty()) {
                payload["attachmentLabel"] = safeLabel
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("chats")
            path = colRef.path
            val docs = colRef.get().await().documents
            if (docs.isNotEmpty()) {
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observePremiumEntitlement(userId: String): Flow<PremiumEntitlement> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val docRef = db.collection("users").document(uid)
            .collection("premiumEntitlement").document(ENTITLEMENT_DOC_ID)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        PremiumEntitlement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: PremiumEntitlement(active = false)
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observePaymentReceipts(userId: String): Flow<List<PaymentReceipt>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val colRef = db.collection("users").document(uid).collection("paymentReceipts")
        val path = colRef.path
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PaymentReceipt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeEarnSummary(userId: String): Flow<EarnSummary> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val docRef = db.collection("users").document(uid)
            .collection("earnSummary").document(EARN_BALANCE_DOC_ID)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        EarnSummary::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: EarnSummary(userId = uid)
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeEarnLedger(userId: String): Flow<List<EarnLedgerEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val colRef = db.collection("users").document(uid).collection("earnLedger")
        val path = colRef.path
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EarnLedgerEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeWithdrawals(userId: String): Flow<List<WithdrawalRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val colRef = db.collection("users").document(uid).collection("withdrawals")
        val path = colRef.path
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WithdrawalRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    companion object {
        const val PREFS_DOC_ID = "settings"
        const val ENTITLEMENT_DOC_ID = "status"
        const val EARN_BALANCE_DOC_ID = "balance"
    }
}
