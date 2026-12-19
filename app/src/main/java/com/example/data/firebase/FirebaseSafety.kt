package com.example.data.firebase

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

private const val FIREBASE_SAFETY_TAG = "FirebaseSafety"

/**
 * Returns null instead of crashing when Firebase has not been initialized or is unavailable.
 * Offline UPSC features must remain usable on devices without Google Play services.
 */
fun firebaseAuthOrNull(): FirebaseAuth? = runCatching {
    Firebase.auth
}.getOrElse { error ->
    Log.w(FIREBASE_SAFETY_TAG, "Firebase Auth is unavailable", error)
    null
}

fun currentFirebaseUserOrNull(): FirebaseUser? = runCatching {
    firebaseAuthOrNull()?.currentUser
}.getOrNull()

/**
 * Credential Manager is optional. A missing provider must not prevent the app from opening.
 */
fun createCredentialManagerOrNull(context: Context): CredentialManager? = runCatching {
    CredentialManager.create(context.applicationContext)
}.getOrElse { error ->
    Log.w(FIREBASE_SAFETY_TAG, "Credential Manager is unavailable", error)
    null
}
