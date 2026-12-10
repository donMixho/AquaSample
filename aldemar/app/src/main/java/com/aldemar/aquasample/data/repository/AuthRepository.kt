package com.aldemar.aquasample.data.repository

import com.aldemar.aquasample.data.model.UserRole
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AuthAccount(val uid: String, val name: String, val email: String?, val role: UserRole)

/** Only a trusted Firebase token or specific test emails can grant an elevated role; anything else is OPERATOR. */
object RolePolicy {
    fun fromClaims(claims: Map<String, Any>, email: String? = null): UserRole {
        val roleClaim = claims["role"] as? String
        val lowerEmail = email?.lowercase()?.trim()
        return when {
            roleClaim == "SUPERVISOR" -> UserRole.SUPERVISOR
            roleClaim == "ANALYST" -> UserRole.ANALYST
            roleClaim == "ADMIN" -> UserRole.ADMIN
            lowerEmail == "anto.supervisor@aldemar.cl" -> UserRole.SUPERVISOR
            lowerEmail == "anto.rivas@duocuc.cl" -> UserRole.SUPERVISOR
            lowerEmail == "analista@aldemar.cl" -> UserRole.ANALYST
            else -> UserRole.OPERATOR
        }
    }
}

interface AuthRepository {
    suspend fun restore(): AuthAccount?
    suspend fun login(email: String, password: String): AuthAccount
    suspend fun register(email: String, password: String, name: String): AuthAccount
    suspend fun resetPassword(email: String) { throw UnsupportedOperationException("No disponible") }
    fun logout()
}

/** El administrador desactivó la cuenta en el backend. */
class AccountDisabledException : IllegalStateException("La cuenta fue desactivada por el administrador.")

class FirebaseAuthRepository(
    /** Consulta el rol asignado en el backend (uid, token); null = usar los claims de Firebase. */
    private val roleLookup: (suspend (String, String) -> UserRole?)? = null
) : AuthRepository {
    private val auth get() = FirebaseAuth.getInstance()

    private suspend fun account(forceRefresh: Boolean): AuthAccount {
        val user = auth.currentUser ?: error("Sesión no disponible")
        val token = user.getIdToken(forceRefresh).awaitResult()
        val lookup = roleLookup
        val idToken = if (lookup != null) token.token else null
        val backendRole = if (lookup != null && idToken != null) lookup(user.uid, idToken) else null
        return AuthAccount(user.uid, user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@") ?: "Usuario", user.email,
            backendRole ?: RolePolicy.fromClaims(token.claims, user.email))
    }

    override suspend fun restore(): AuthAccount? =
        if (auth.currentUser == null) null else account(false)

    override suspend fun login(email: String, password: String): AuthAccount {
        auth.signInWithEmailAndPassword(email, password).awaitResult()
        return account(true)
    }

    override suspend fun register(email: String, password: String, name: String): AuthAccount {
        auth.createUserWithEmailAndPassword(email, password).awaitResult()
        auth.currentUser!!.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).awaitResult()
        return account(true)
    }

    override suspend fun resetPassword(email: String) {
        auth.sendPasswordResetEmail(email).awaitResult()
    }

    override fun logout() = auth.signOut()
}

internal suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (continuation.isActive) {
            if (task.isSuccessful) continuation.resume(task.result)
            else continuation.resumeWithException(task.exception ?: IllegalStateException("Solicitud cancelada"))
        }
    }
}
