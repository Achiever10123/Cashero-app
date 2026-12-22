package org.cashero.ai.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?,
): Exception {
    val auth = Firebase.auth
    val currentUser = auth.currentUser
    val errInfo = buildJsonObject {
        put("error", error.message ?: error.toString())
        put("operationType", operationType.name.lowercase())
        put("path", path ?: "")
        put("authInfo", buildJsonObject {
            put("userId", currentUser?.uid)
            put("email", currentUser?.email)
            put("emailVerified", currentUser?.isEmailVerified)
            put("isAnonymous", currentUser?.isAnonymous)
            put("tenantId", currentUser?.tenantId)
            put("providerInfo", buildJsonArray {
                currentUser?.providerData?.forEach { profile ->
                    add(buildJsonObject {
                        put("providerId", profile.providerId)
                        put("displayName", profile.displayName)
                        put("email", profile.email)
                    })
                }
            })
        })
    }
    val jsonString = errInfo.toString()
    Log.e("FirestoreError", jsonString, error)
    return if (error is Exception) error else Exception(error.message ?: jsonString, error)
}
