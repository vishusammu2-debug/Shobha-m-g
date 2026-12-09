package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.UsageQuota
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class ImageQuotaCheckResult(
    val allowed: Boolean,
    val isPremium: Boolean,
    val imagesGenerated: Int,
    val imageLimit: Int,
    val imagesRemaining: Int?,
    val blockReason: String? = null,
)

data class UploadQuotaCheckResult(
    val allowed: Boolean,
    val isPremium: Boolean,
    val uploadsUsed: Int,
    val uploadLimit: Int,
    val uploadsRemaining: Int?,
    val blockReason: String? = null,
)

class UsageQuotaRepository(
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
            ?: throw IllegalStateException("Google Sign-In required before tracking account usage.")

    fun observeUsageQuota(userId: String): Flow<UsageQuota> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Session user mismatch" }
        val docRef = db.collection("users").document(uid)
            .collection("usageQuota").document(QUOTA_SUMMARY_DOC_ID)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UsageQuota::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UsageQuota(userId = uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Records an AI image credit ONLY AFTER Gemini returns a valid generated image.
     * Uses an idempotent `usageEvents/{requestId}` document inside a Firestore transaction so
     * failed, cancelled, or duplicate requests never consume Free credits, and Firestore security
     * rules strictly reject Free increments beyond 10 images.
     */
    suspend fun recordSuccessfulImageGeneration(
        userId: String,
        requestId: String,
    ): Result<Unit> {
        val cleanRequestId = requestId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val docPath = "users/$userId/usageQuota/$QUOTA_SUMMARY_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Session user mismatch" }

            val quotaRef = db.collection("users").document(uid)
                .collection("usageQuota").document(QUOTA_SUMMARY_DOC_ID)
            val eventRef = db.collection("users").document(uid)
                .collection("usageEvents").document(cleanRequestId)

            db.runTransaction { tx ->
                val existingEvent = tx.get(eventRef)
                if (existingEvent.exists()) {
                    return@runTransaction null
                }

                val quotaSnap = tx.get(quotaRef)
                tx.set(
                    eventRef,
                    mapOf(
                        "userId" to uid,
                        "eventType" to "IMAGE_GEN",
                        "requestId" to cleanRequestId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )

                if (!quotaSnap.exists()) {
                    tx.set(
                        quotaRef,
                        mapOf(
                            "userId" to uid,
                            "imagesGenerated" to 1,
                            "uploadsUsed" to 0,
                            "imageLimit" to UsageQuota.DEFAULT_FREE_IMAGE_LIMIT,
                            "uploadLimit" to UsageQuota.DEFAULT_FREE_UPLOAD_LIMIT,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    val currentImages = (quotaSnap.getLong("imagesGenerated") ?: 0L).toInt()
                    tx.update(
                        quotaRef,
                        mapOf(
                            "imagesGenerated" to (currentImages + 1),
                            "imageLimit" to UsageQuota.DEFAULT_FREE_IMAGE_LIMIT,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Records file upload usage ONLY when attachments succeed in a turn.
     * AI text and voice questions are unlimited for all accounts and are never blocked or capped.
     */
    suspend fun recordSuccessfulUploadUsage(
        userId: String,
        requestId: String,
        uploadCount: Int,
    ): Result<Unit> {
        if (uploadCount <= 0) return Result.success(Unit)
        val cleanRequestId = requestId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val docPath = "users/$userId/usageQuota/$QUOTA_SUMMARY_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Session user mismatch" }

            val quotaRef = db.collection("users").document(uid)
                .collection("usageQuota").document(QUOTA_SUMMARY_DOC_ID)
            val eventRef = db.collection("users").document(uid)
                .collection("usageEvents").document(cleanRequestId)

            db.runTransaction { tx ->
                val existingEvent = tx.get(eventRef)
                if (existingEvent.exists()) {
                    return@runTransaction null
                }

                val quotaSnap = tx.get(quotaRef)
                val safeUploadDelta = uploadCount.coerceIn(1, 5)
                tx.set(
                    eventRef,
                    mapOf(
                        "userId" to uid,
                        "eventType" to "UPLOAD",
                        "requestId" to cleanRequestId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )

                if (!quotaSnap.exists()) {
                    tx.set(
                        quotaRef,
                        mapOf(
                            "userId" to uid,
                            "imagesGenerated" to 0,
                            "uploadsUsed" to safeUploadDelta,
                            "imageLimit" to UsageQuota.DEFAULT_FREE_IMAGE_LIMIT,
                            "uploadLimit" to UsageQuota.DEFAULT_FREE_UPLOAD_LIMIT,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    val currentUploads = (quotaSnap.getLong("uploadsUsed") ?: 0L).toInt()
                    tx.update(
                        quotaRef,
                        mapOf(
                            "uploadsUsed" to (currentUploads + safeUploadDelta),
                            "imageLimit" to UsageQuota.DEFAULT_FREE_IMAGE_LIMIT,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val QUOTA_SUMMARY_DOC_ID = "summary"

        fun evaluateImageGenerationQuota(
            quota: UsageQuota,
            isPremiumActive: Boolean,
            requestedImages: Int = 1,
        ): ImageQuotaCheckResult {
            val limit = quota.imageLimit.takeIf { it > 0 } ?: UsageQuota.DEFAULT_FREE_IMAGE_LIMIT
            val used = quota.imagesGenerated.coerceAtLeast(0)

            if (isPremiumActive) {
                return ImageQuotaCheckResult(
                    allowed = true,
                    isPremium = true,
                    imagesGenerated = used,
                    imageLimit = limit,
                    imagesRemaining = null,
                    blockReason = null,
                )
            }

            val remaining = (limit - used).coerceAtLeast(0)
            if (used + requestedImages > limit) {
                return ImageQuotaCheckResult(
                    allowed = false,
                    isPremium = false,
                    imagesGenerated = used,
                    imageLimit = limit,
                    imagesRemaining = remaining,
                    blockReason = "You have used all $limit/$limit Free AI image generations on this account. Upgrade to Aetheron AI Premium (₹19) to continue generating images.",
                )
            }

            return ImageQuotaCheckResult(
                allowed = true,
                isPremium = false,
                imagesGenerated = used,
                imageLimit = limit,
                imagesRemaining = remaining,
                blockReason = null,
            )
        }

        fun evaluateUploadQuota(
            quota: UsageQuota,
            isPremiumActive: Boolean,
            requestedUploads: Int,
        ): UploadQuotaCheckResult {
            val uLimit = quota.uploadLimit.takeIf { it > 0 } ?: UsageQuota.DEFAULT_FREE_UPLOAD_LIMIT
            val usedU = quota.uploadsUsed.coerceAtLeast(0)

            if (isPremiumActive) {
                return UploadQuotaCheckResult(
                    allowed = true,
                    isPremium = true,
                    uploadsUsed = usedU,
                    uploadLimit = uLimit,
                    uploadsRemaining = null,
                    blockReason = null,
                )
            }

            val uRemaining = (uLimit - usedU).coerceAtLeast(0)
            if (requestedUploads > 0 && usedU + requestedUploads > uLimit) {
                return UploadQuotaCheckResult(
                    allowed = false,
                    isPremium = false,
                    uploadsUsed = usedU,
                    uploadLimit = uLimit,
                    uploadsRemaining = uRemaining,
                    blockReason = "Free file upload limit reached ($usedU/$uLimit uploads used). Upgrade to Aetheron AI Premium (₹19) for unlimited file uploads.",
                )
            }

            return UploadQuotaCheckResult(
                allowed = true,
                isPremium = false,
                uploadsUsed = usedU,
                uploadLimit = uLimit,
                uploadsRemaining = uRemaining,
                blockReason = null,
            )
        }
    }
}
