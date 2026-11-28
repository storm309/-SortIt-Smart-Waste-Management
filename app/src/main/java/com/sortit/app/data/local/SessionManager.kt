package com.sortit.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.sortit.app.model.UserRole
import com.sortit.app.model.UserSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import java.util.UUID

private val Context.sessionDataStore by preferencesDataStore(name = "sortit_user_session")

/**
 * Offline-First Session & Real-Time User Profile Manager
 * Maintains real logged-in citizen/student/worker/admin state without static placeholders
 */
class SessionManager private constructor(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.IO)
    private var firestoreListener: ListenerRegistration? = null

    private val KEY_USER_ID = stringPreferencesKey("session_user_id")
    private val KEY_NAME = stringPreferencesKey("session_name")
    private val KEY_EMAIL = stringPreferencesKey("session_email")
    private val KEY_ROLE = stringPreferencesKey("session_role")
    private val KEY_CAMPUS_ID = stringPreferencesKey("session_campus_id")
    private val KEY_DEPT = stringPreferencesKey("session_dept")
    private val KEY_ECO_SCORE = intPreferencesKey("session_eco_score")

    // Empty unauthenticated placeholder session
    private val emptySession = UserSession(
        userId = "",
        name = "",
        email = "",
        role = UserRole.STUDENT,
        campusId = "",
        department = "",
        ecoScore = 0,
        binsClearedCount = 0
    )

    private val _currentSession = MutableStateFlow<UserSession>(emptySession)
    val currentSession: StateFlow<UserSession> = _currentSession.asStateFlow()

    private val _isLoggedIn = MutableStateFlow<Boolean>(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _isSessionLoaded = MutableStateFlow<Boolean>(false)
    val isSessionLoaded: StateFlow<Boolean> = _isSessionLoaded.asStateFlow()

    init {
        scope.launch {
            loadSessionFromDataStore()
        }
    }

    private suspend fun loadSessionFromDataStore() {
        try {
            val prefs = context.sessionDataStore.data.first()
            val email = prefs[KEY_EMAIL]
            val savedName = prefs[KEY_NAME]

            if (!email.isNullOrBlank() && !savedName.isNullOrBlank()) {
                val roleStr = prefs[KEY_ROLE]
                val session = UserSession(
                    userId = prefs[KEY_USER_ID] ?: FirebaseAuth.getInstance().currentUser?.uid ?: "user_${System.currentTimeMillis()}",
                    name = savedName,
                    email = email,
                    role = UserRole.fromKey(roleStr),
                    campusId = prefs[KEY_CAMPUS_ID] ?: "LPU-2026",
                    department = prefs[KEY_DEPT] ?: "Lovely Professional University",
                    ecoScore = prefs[KEY_ECO_SCORE] ?: 100
                )
                _currentSession.value = session
                _isLoggedIn.value = true
                attachFirestoreProfileListener(session.userId)
            } else {
                // Check if FirebaseAuth already has a user
                val currentAuthUser = FirebaseAuth.getInstance().currentUser
                if (currentAuthUser != null && !currentAuthUser.email.isNullOrBlank()) {
                    val emailStr = currentAuthUser.email ?: ""
                    val nameStr = currentAuthUser.displayName?.ifBlank { null } ?: emailStr.substringBefore("@")
                    val session = UserSession(
                        userId = currentAuthUser.uid,
                        name = nameStr,
                        email = emailStr,
                        role = UserRole.STUDENT,
                        campusId = "LPU-${currentAuthUser.uid.take(5).uppercase()}",
                        department = "Lovely Professional University",
                        ecoScore = 150
                    )
                    _currentSession.value = session
                    _isLoggedIn.value = true
                    persistSession(session)
                    attachFirestoreProfileListener(currentAuthUser.uid)
                } else {
                    _isLoggedIn.value = false
                }
            }
        } catch (_: Exception) {
            _isLoggedIn.value = false
        } finally {
            _isSessionLoaded.value = true
        }
    }

    fun setSession(session: UserSession) {
        _currentSession.value = session
        _isLoggedIn.value = true
        persistSession(session)
        attachFirestoreProfileListener(session.userId)
    }

    fun login(email: String, role: UserRole, name: String = "", campusId: String = "") {
        val cleanEmail = email.trim().lowercase()
        val resolvedName = when {
            name.isNotBlank() -> name.trim()
            else -> cleanEmail.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
        }
        val resolvedCampusId = when {
            campusId.isNotBlank() -> campusId.trim()
            else -> "LPU-${(1000..9999).random()}"
        }

        val authUser = FirebaseAuth.getInstance().currentUser
        val authUid = if (authUser != null && authUser.email?.trim().equals(cleanEmail, ignoreCase = true)) {
            authUser.uid
        } else {
            "user_${cleanEmail.replace("@", "_").replace(".", "_")}"
        }
        val session = UserSession(
            userId = authUid,
            name = resolvedName,
            email = cleanEmail,
            role = role,
            campusId = resolvedCampusId,
            department = "Lovely Professional University",
            ecoScore = 150
        )
        setSession(session)
    }

    fun register(name: String, email: String, role: UserRole, campusId: String, dept: String) {
        val cleanEmail = email.trim().lowercase()
        val authUser = FirebaseAuth.getInstance().currentUser
        val authUid = if (authUser != null && authUser.email?.trim().equals(cleanEmail, ignoreCase = true)) {
            authUser.uid
        } else {
            "user_${cleanEmail.replace("@", "_").replace(".", "_")}"
        }
        val session = UserSession(
            userId = authUid,
            name = name.trim(),
            email = cleanEmail,
            role = role,
            campusId = campusId.trim().ifBlank { "LPU-${(1000..9999).random()}" },
            department = dept.trim().ifBlank { "Lovely Professional University" },
            ecoScore = 150
        )
        setSession(session)
    }

    fun switchRole(role: UserRole) {
        val current = _currentSession.value
        // Retain the real user's actual name, email, and ID — do NOT overwrite with static hardcoded names
        val switched = current.copy(
            role = role
        )
        setSession(switched)
    }

    fun addEcoPoints(points: Int) {
        val current = _currentSession.value
        val updated = current.copy(ecoScore = current.ecoScore + points)
        setSession(updated)
    }

    fun updateCampus(newCampus: String) {
        val current = _currentSession.value
        val updated = current.copy(department = newCampus)
        setSession(updated)
        if (!current.userId.startsWith("guest_")) {
            scope.launch {
                try {
                    FirebaseFirestore.getInstance().collection("users")
                        .document(current.userId)
                        .set(mapOf("department" to newCampus), SetOptions.merge())
                } catch (_: Exception) {}
            }
        }
    }

    fun logout() {
        firestoreListener?.remove()
        firestoreListener = null
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {}
        _isLoggedIn.value = false
        _currentSession.value = emptySession
        scope.launch {
            context.sessionDataStore.edit { it.clear() }
        }
    }

    fun clearAllDataAndReset(onComplete: () -> Unit = {}) {
        firestoreListener?.remove()
        firestoreListener = null
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {}
        _isLoggedIn.value = false
        _currentSession.value = emptySession
        scope.launch {
            try {
                context.sessionDataStore.edit { it.clear() }
            } catch (_: Exception) {}
            try {
                withContext(Dispatchers.IO) {
                    com.sortit.app.data.local.SortItDatabase.getDatabase(context).clearAllTables()
                }
            } catch (_: Exception) {}
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    private fun attachFirestoreProfileListener(userId: String) {
        if (userId.isBlank() || userId.startsWith("guest_")) return
        firestoreListener?.remove()
        firestoreListener = FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                val current = _currentSession.value
                // Guard: Discard stale snapshots that do not belong to active user
                if (current.userId != userId) return@addSnapshotListener
                val docEmail = snapshot.getString("email")
                if (docEmail != null && current.email.isNotBlank() && !docEmail.equals(current.email, ignoreCase = true)) {
                    return@addSnapshotListener
                }

                val name = snapshot.getString("name")
                val roleStr = snapshot.getString("role")
                val campusId = snapshot.getString("campusId")
                val dept = snapshot.getString("department")
                val ecoScore = snapshot.getLong("ecoScore")?.toInt()

                val updated = current.copy(
                    name = name ?: current.name,
                    role = if (roleStr != null) UserRole.fromKey(roleStr) else current.role,
                    campusId = campusId ?: current.campusId,
                    department = dept ?: current.department,
                    ecoScore = ecoScore ?: current.ecoScore
                )
                if (updated != current) {
                    _currentSession.value = updated
                    scope.launch {
                        context.sessionDataStore.edit { prefs ->
                            prefs[KEY_NAME] = updated.name
                            prefs[KEY_ROLE] = updated.role.roleKey
                            prefs[KEY_CAMPUS_ID] = updated.campusId
                            prefs[KEY_DEPT] = updated.department
                            prefs[KEY_ECO_SCORE] = updated.ecoScore
                        }
                    }
                }
            }
    }

    private fun persistSession(session: UserSession) {
        scope.launch {
            context.sessionDataStore.edit { prefs ->
                prefs[KEY_USER_ID] = session.userId
                prefs[KEY_NAME] = session.name
                prefs[KEY_EMAIL] = session.email
                prefs[KEY_ROLE] = session.role.roleKey
                prefs[KEY_CAMPUS_ID] = session.campusId
                prefs[KEY_DEPT] = session.department
                prefs[KEY_ECO_SCORE] = session.ecoScore
            }
            // Store user session in real time in Firebase Firestore
            runCatching {
                FirebaseFirestore.getInstance().collection("users")
                    .document(session.userId)
                    .set(
                        mapOf(
                            "uid" to session.userId,
                            "name" to session.name,
                            "email" to session.email,
                            "role" to session.role.roleKey,
                            "campusId" to session.campusId,
                            "department" to session.department,
                            "ecoScore" to session.ecoScore,
                            "lastActive" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    ).await()
            }
        }
    }

    companion object {
        @Volatile
        private var instance: SessionManager? = null

        fun getInstance(context: Context): SessionManager {
            return instance ?: synchronized(this) {
                instance ?: SessionManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
