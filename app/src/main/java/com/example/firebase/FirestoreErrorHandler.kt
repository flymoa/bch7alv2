package com.example.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONObject

enum class OperationType {
    CREATE, UPDATE, DELETE, LIST, GET, WRITE
}

fun handleFirestoreError(
    error: Exception,
    operationType: OperationType,
    path: String?,
): String {
    val user = Firebase.auth.currentUser
    val payload = JSONObject().apply {
        put("error", error.message ?: error.javaClass.simpleName)
        put("operationType", operationType.name)
        put("path", path ?: "")
        put("uid", user?.uid ?: "unauthenticated")
    }
    Log.e("FirestoreError", payload.toString(), error)
    return error.localizedMessage ?: "Erreur Firestore ($operationType)"
}
