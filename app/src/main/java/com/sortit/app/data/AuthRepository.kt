package com.sortit.app.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.sortit.app.model.UserRole
import com.sortit.app.model.UserSession
import kotlinx.coroutines.tasks.await

class AuthRepository {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val TAG = "AuthRepository"

    fun getCurrentUserId(): String? = auth.currentUser?.uid
    fun getCurrentUser(): FirebaseUser? = auth.currentUser
    fun isLoggedIn(): Boolean = auth.currentUser != null

    suspend fun ensureSignedIn(): String? {
        return try {
            val user = auth.currentUser
            if (user != null) {
                user.uid
            } else {
                val result = auth.signInAnonymously().await()
                result.user?.uid
            }
        } catch (e: Exception) {
            Log.w(TAG, "Anonymous sign in failed/offline: ${e.message}")
            null
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<UserSession> {
        return try {
            val cleanEmail = email.trim().lowercase()

            // 1. Sign out any existing different account so old UID credentials do not leak
            try {
                if (auth.currentUser != null && auth.currentUser?.email?.lowercase() != cleanEmail) {
                    auth.signOut()
                }
            } catch (_: Exception) {}

            // 2. Query Firestore users collection by email FIRST to find this user's true registered identity
            var profileDoc: com.google.firebase.firestore.DocumentSnapshot? = null
            try {
                val query = firestore.collection("users")
                    .whereEqualTo("email", cleanEmail)
                    .limit(1)
                    .get()
                    .await()
                if (!query.isEmpty) {
                    profileDoc = query.documents.first()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Query users by lowercase email failed: ${e.message}")
            }

            if (profileDoc == null) {
                try {
                    val query = firestore.collection("users")
                        .whereEqualTo("email", email.trim())
                        .limit(1)
                        .get()
                        .await()
                    if (!query.isEmpty) {
                        profileDoc = query.documents.first()
                    }
                } catch (_: Exception) {}
            }

            // 3. Attempt Firebase Auth sign-in
            var authException: Exception? = null
            val authResult = try {
                auth.signInWithEmailAndPassword(cleanEmail, password).await()
            } catch (authEx: Exception) {
                authException = authEx
                Log.w(TAG, "FirebaseAuth signIn error: ${authEx.message}")
                null
            }

            val currentAuthUid = authResult?.user?.uid

            // If profileDoc was not found yet, check document by the newly authenticated UID
            if (profileDoc == null && currentAuthUid != null) {
                try {
                    val doc = firestore.collection("users").document(currentAuthUid).get().await()
                    if (doc.exists()) profileDoc = doc
                } catch (_: Exception) {}
            }

            // STRICT: Only registered accounts with valid credentials are permitted to log in!
            if (authResult == null && profileDoc == null) {
                return Result.failure(
                    IllegalArgumentException("No account registered with $cleanEmail. Please register first.")
                )
            }

            if (authResult == null) {
                val msg = authException?.message
                val cleanMsg = when {
                    msg?.contains("password", ignoreCase = true) == true -> "Incorrect password for $cleanEmail. Please try again."
                    msg?.contains("user-not-found", ignoreCase = true) == true -> "No account registered with $cleanEmail. Please register first."
                    else -> "Invalid credentials for $cleanEmail. Please verify your email and password."
                }
                return Result.failure(IllegalArgumentException(cleanMsg))
            }

            // Verify that this user has an active registered profile in Firestore users collection
            if (profileDoc == null || !profileDoc.exists()) {
                try {
                    val doc = firestore.collection("users").document(currentAuthUid!!).get().await()
                    if (doc.exists()) profileDoc = doc
                } catch (_: Exception) {}
            }

            if (profileDoc == null || !profileDoc.exists()) {
                try { auth.signOut() } catch (_: Exception) {}
                return Result.failure(
                    IllegalArgumentException("No registered profile found for $cleanEmail. Please create an account first.")
                )
            }

            val finalUid = currentAuthUid ?: profileDoc.getString("uid") ?: profileDoc.id
            val name = profileDoc.getString("name")?.ifBlank { null }
                ?: cleanEmail.substringBefore("@").replace(".", " ").split(" ")
                    .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

            val roleKey = profileDoc.getString("role") ?: "student"
            val campusId = profileDoc.getString("campusId") ?: "CU-${(1000..9999).random()}"
            val dept = profileDoc.getString("department") ?: "LPU Campus"
            val ecoScore = (profileDoc.getLong("ecoScore") ?: 120L).toInt()

            val session = UserSession(
                userId = finalUid,
                name = name,
                email = cleanEmail,
                role = UserRole.fromKey(roleKey),
                campusId = campusId,
                department = dept,
                ecoScore = ecoScore
            )
            Result.success(session)
        } catch (e: Exception) {
            Log.e(TAG, "signInWithEmail failed", e)
            Result.failure(e)
        }
    }

    suspend fun registerWithEmail(
        name: String,
        email: String,
        password: String,
        role: UserRole,
        campusId: String,
        department: String
    ): Result<UserSession> {
        return try {
            val cleanEmail = email.trim().lowercase()

            // 1. Force check: from one email ONLY one account can exist across ALL roles
            var existingProfile: com.google.firebase.firestore.DocumentSnapshot? = null
            try {
                val q = firestore.collection("users")
                    .whereEqualTo("email", cleanEmail)
                    .limit(1)
                    .get()
                    .await()
                if (!q.isEmpty) {
                    existingProfile = q.documents.first()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Check existing user by email query: ${e.message}")
            }

            if (existingProfile != null && existingProfile.exists()) {
                val existingRoleKey = existingProfile.getString("role") ?: "student"
                val existingRole = UserRole.fromKey(existingRoleKey)
                val existingName = existingProfile.getString("name") ?: "User"
                return Result.failure(
                    IllegalStateException("An account with this email already exists for $existingName ($cleanEmail) registered as ${existingRole.displayName}. Only one account can exist per email address regardless of role.")
                )
            }

            // 2. Force sign out of any currently active user session before creating a new account
            try {
                auth.signOut()
            } catch (_: Exception) {}

            var authResult: com.google.firebase.auth.AuthResult? = null
            try {
                authResult = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            } catch (authEx: com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                return Result.failure(
                    IllegalStateException("This email address ($cleanEmail) is already registered. Only one account can exist per email.")
                )
            } catch (authEx: Exception) {
                Log.w(TAG, "FirebaseAuth createUser error: ${authEx.message}")
                if (authEx.message?.contains("already in use", ignoreCase = true) == true) {
                    return Result.failure(
                        IllegalStateException("This email address ($cleanEmail) is already registered. Only one account can exist per email.")
                    )
                }
            }

            val uid = authResult?.user?.uid ?: "user_${cleanEmail.replace("@", "_").replace(".", "_")}"

            val session = UserSession(
                userId = uid,
                name = name.trim(),
                email = cleanEmail,
                role = role,
                campusId = campusId.trim().ifBlank { "CU-${(1000..9999).random()}" },
                department = department.trim().ifBlank { "University Campus" },
                ecoScore = 150
            )

            // Save in Firestore users collection in real time
            try {
                firestore.collection("users").document(uid).set(
                    mapOf(
                        "uid" to uid,
                        "name" to session.name,
                        "email" to session.email,
                        "role" to session.role.roleKey,
                        "campusId" to session.campusId,
                        "department" to session.department,
                        "ecoScore" to session.ecoScore,
                        "createdAt" to System.currentTimeMillis(),
                        "lastActive" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
            } catch (firestoreEx: Exception) {
                Log.w(TAG, "Firestore write deferred/offline: ${firestoreEx.message}")
            }

            Result.success(session)
        } catch (e: Exception) {
            Log.e(TAG, "registerWithEmail failed", e)
            Result.failure(e)
        }
    }

    suspend fun purgeAllRegisteredAccountsAndData(): Boolean {
        return try {
            // 1. Delete all users in Firestore
            val usersSnap = firestore.collection("users").get().await()
            for (doc in usersSnap.documents) {
                doc.reference.delete().await()
            }
            // 2. Delete all complaints and their message subcollections
            val complaintsSnap = firestore.collection("complaints").get().await()
            for (doc in complaintsSnap.documents) {
                val msgsSnap = doc.reference.collection("messages").get().await()
                for (mDoc in msgsSnap.documents) {
                    mDoc.reference.delete().await()
                }
                doc.reference.delete().await()
            }
            // 3. Delete all notifications
            val notifsSnap = firestore.collection("notifications").get().await()
            for (doc in notifsSnap.documents) {
                doc.reference.delete().await()
            }
            // 4. Sign out
            try {
                auth.signOut()
            } catch (_: Exception) {}
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error purging accounts and data", e)
            false
        }
    }

    suspend fun syncUserProfile(
        userId: String,
        name: String,
        email: String,
        role: String,
        campusId: String,
        department: String
    ): Boolean {
        return try {
            firestore.collection("users").document(userId).set(
                mapOf(
                    "uid" to userId,
                    "name" to name,
                    "email" to email,
                    "role" to role,
                    "campusId" to campusId,
                    "department" to department,
                    "lastActive" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
            true
        } catch (e: Exception) {
            Log.w(TAG, "User profile sync deferred/offline: ${e.message}")
            false
        }
    }

    suspend fun getUserRole(): String? {
        val uid = getCurrentUserId() ?: return null
        return try {
            val doc = firestore.collection("users").document(uid).get().await()
            doc.getString("role") ?: "citizen"
        } catch (e: Exception) { "citizen" }
    }

    suspend fun getUserName(): String? {
        val uid = getCurrentUserId() ?: return null
        return try {
            val doc = firestore.collection("users").document(uid).get().await()
            doc.getString("name")
        } catch (e: Exception) { null }
    }

    fun logout() {
        try {
            auth.signOut()
        } catch (_: Exception) {}
    }
}