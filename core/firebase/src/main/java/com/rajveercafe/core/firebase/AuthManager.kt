package com.rajveercafe.core.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.userProfileChangeRequest
import com.rajveercafe.core.common.SequentialAuthFlow
import com.rajveercafe.core.common.VerificationGate
import com.rajveercafe.core.common.VerificationGateResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Unwraps ContextWrapper (e.g., Compose AlertDialog / ModalBottomSheet ContextThemeWrapper)
 * recursively to find the host Activity for Credential Manager and Phone Auth.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

data class AuthSnapshot(
  val uid: String = "",
  val displayName: String = "",
  val email: String = "",
  val phoneNumber: String = "",
  val emailVerified: Boolean = false,
  val phoneVerified: Boolean = false,
  val providers: List<String> = emptyList(),
) {
  val verificationStatus: VerificationGateResult
    get() = VerificationGate.evaluate(
      emailVerified = emailVerified,
      phoneVerified = phoneVerified,
      phoneNumber = phoneNumber,
    )

  companion object {
    fun fromUser(user: FirebaseUser?): AuthSnapshot? {
      if (user == null) return null
      val providerIds = user.providerData.map { it.providerId }
      val hasPhoneProvider = providerIds.contains(PhoneAuthProvider.PROVIDER_ID)
      val phone = user.phoneNumber.orEmpty()
      return AuthSnapshot(
        uid = user.uid,
        displayName = user.displayName.orEmpty(),
        email = user.email.orEmpty(),
        phoneNumber = phone,
        emailVerified = user.isEmailVerified,
        phoneVerified = hasPhoneProvider && phone.startsWith("+"),
        providers = providerIds,
      )
    }
  }
}

sealed interface PhoneOtpEvent {
  data class CodeSent(
    val verificationId: String,
    val forceResendingToken: PhoneAuthProvider.ForceResendingToken,
  ) : PhoneOtpEvent
  data class Verified(val snapshot: AuthSnapshot) : PhoneOtpEvent
  data class Error(val message: String, val isCollision: Boolean = false) : PhoneOtpEvent
}

/**
 * Unified Authentication Manager:
 * 1. Customer App: Real Firebase Phone OTP Authentication (registration & login).
 *    Email is stored strictly as a profile field; email verification is NOT required.
 * 2. Admin App: Google Sign-In via Credential Manager and authorized Email/Password sign-in.
 */
class AuthManager(private val auth: FirebaseAuth) {

  fun currentSnapshot(): AuthSnapshot? = AuthSnapshot.fromUser(auth.currentUser)

  fun attemptAutoGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    webClientId: String,
    scope: CoroutineScope,
    onSuccess: (AuthSnapshot) -> Unit,
    onUnauthenticated: () -> Unit,
  ) {
    val existing = currentSnapshot()
    if (existing != null) {
      onSuccess(existing)
      return
    }
    val activity = context.findActivity() ?: run {
      onUnauthenticated()
      return
    }
    if (webClientId.isBlank()) {
      onUnauthenticated()
      return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(webClientId)
      .setAutoSelectEnabled(true)
      .build()
    val request = GetCredentialRequest.Builder()
      .addCredentialOption(googleIdOption)
      .build()

    scope.launch {
      try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
          val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
          AuthSnapshot.fromUser(result.user)?.let(onSuccess) ?: onUnauthenticated()
        } else {
          onUnauthenticated()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        onUnauthenticated()
      }
    }
  }

  fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    webClientId: String,
    scope: CoroutineScope,
    onSuccess: (AuthSnapshot) -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit,
  ) {
    val activity = context.findActivity() ?: run {
      onError("Unable to launch Google Sign-In without an Activity context.")
      return
    }
    if (webClientId.isBlank()) {
      onError("Google Sign-In configuration missing: default_web_client_id not found.")
      return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

    scope.launch {
      try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
          val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
          val snap = AuthSnapshot.fromUser(result.user)
          if (snap != null) onSuccess(snap) else onError("Sign-in succeeded but user session is empty.")
        } else {
          onError("Unexpected credential type returned.")
        }
      } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        onCancelled()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e("Auth", "Google Sign-In failed", e)
        onError(mapAuthError(e, "Google", "Google Sign-In failed.").message ?: "Google Sign-In failed.")
      }
    }
  }

  private fun mapAuthError(e: Exception, providerLabel: String, fallback: String): Exception {
    val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
    val raw = e.message.orEmpty()
    val friendly = when {
      code == "ERROR_OPERATION_NOT_ALLOWED" ||
        raw.contains("operation is not allowed", ignoreCase = true) ||
        raw.contains("sign-in provider is disabled", ignoreCase = true) -> {
        val hint = if (providerLabel == "Email/Password") {
          "Enable it in Firebase Console → Authentication → Sign-in method → Email/Password, or use \"Continue with Google\" above."
        } else {
          "Enable it in Firebase Console → Authentication → Sign-in method → $providerLabel."
        }
        "$providerLabel sign-in is disabled for project gen-lang-client-0945658811. $hint"
      }
      code == "ERROR_EMAIL_ALREADY_IN_USE" ->
        "An account with this email already exists. Switch to Sign In, or sign in with Google."
      code == "ERROR_INVALID_CREDENTIAL" || code == "ERROR_WRONG_PASSWORD" ->
        "Incorrect email or password. Please check your credentials or tap Forgot password."
      code == "ERROR_USER_NOT_FOUND" ->
        "No account found for this email. Switch to Register or use Google Sign-In."
      code == "ERROR_INVALID_EMAIL" ->
        "Please enter a valid email address."
      code == "ERROR_WEAK_PASSWORD" ->
        "Password is too weak. Use at least 6 characters with a mix of letters and numbers."
      code == "ERROR_USER_DISABLED" ->
        "This account has been disabled. Please contact Rajveer Cafe support."
      code == "ERROR_TOO_MANY_REQUESTS" || code == "ERROR_QUOTA_EXCEEDED" ->
        "Too many attempts right now. Please wait a few minutes and try again."
      code == "ERROR_NETWORK_REQUEST_FAILED" ->
        "Network error. Check your internet connection and try again."
      code == "ERROR_CREDENTIAL_ALREADY_IN_USE" || code == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
        "This mobile number is already registered to another Rajveer Cafe account. Switch to Existing Customer Login or use a different number."
      code == "ERROR_INVALID_VERIFICATION_CODE" ->
        "The 6-digit OTP code is incorrect. Please check the SMS and try again."
      code == "ERROR_INVALID_VERIFICATION_ID" ->
        "OTP verification session is no longer valid. Tap Resend OTP or Change Number."
      code == "ERROR_SESSION_EXPIRED" ->
        "This OTP has expired. Tap Resend OTP to request a fresh code."
      code == "ERROR_MISSING_PHONE_NUMBER" || code == "ERROR_INVALID_PHONE_NUMBER" ->
        "Enter a valid 10-digit Indian mobile number (e.g. +919876543210)."
      code == "ERROR_CAPTCHA_CHECK_FAILED" || raw.contains("recaptcha", ignoreCase = true) ->
        "Security check failed. Verify SHA-1/SHA-256 fingerprints and authorized domains in Firebase Console."
      code == "ERROR_REQUIRES_RECENT_LOGIN" ->
        "Please sign out and sign back in before modifying your linked credentials."
      else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }
    return IllegalStateException(friendly, e)
  }

  suspend fun registerWithEmail(displayName: String, email: String, password: String): Result<AuthSnapshot> = try {
    val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
    val user = result.user ?: throw IllegalStateException("Failed to create account.")
    if (displayName.isNotBlank()) {
      user.updateProfile(userProfileChangeRequest { this.displayName = displayName.trim() }).await()
    }
    user.sendEmailVerification().await()
    user.reload().await()
    val snap = AuthSnapshot.fromUser(auth.currentUser)
      ?: return Result.failure(IllegalStateException("Account created but user session is unavailable. Please sign in."))
    Result.success(snap)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.e("Auth", "Email registration failed", e)
    Result.failure(mapAuthError(e, "Email/Password", "Could not create account."))
  }

  suspend fun loginWithEmail(email: String, password: String): Result<AuthSnapshot> = try {
    val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
    result.user?.reload()?.await()
    val snap = AuthSnapshot.fromUser(auth.currentUser)
      ?: throw IllegalStateException("Unable to load signed-in user.")
    Result.success(snap)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.e("Auth", "Email sign-in failed", e)
    Result.failure(mapAuthError(e, "Email/Password", "Email sign-in failed."))
  }

  suspend fun linkEmailPassword(email: String, password: String): Result<AuthSnapshot> = try {
    val user = auth.currentUser ?: throw IllegalStateException("Sign in first before linking email.")
    val credential = EmailAuthProvider.getCredential(email.trim(), password)
    user.linkWithCredential(credential).await()
    if (!user.isEmailVerified) {
      user.sendEmailVerification().await()
    }
    user.reload().await()
    user.getIdToken(true).await()
    val snap = AuthSnapshot.fromUser(auth.currentUser)
      ?: return Result.failure(IllegalStateException("Email linked but user session is unavailable. Please sign in."))
    Result.success(snap)
  } catch (e: CancellationException) {
    throw e
  } catch (e: FirebaseAuthUserCollisionException) {
    Result.failure(
      IllegalStateException("This email is already linked to another Rajveer Cafe account. Sign in to that account instead.")
    )
  } catch (e: Exception) {
    Log.e("Auth", "Email linking failed", e)
    Result.failure(mapAuthError(e, "Email/Password", "Could not link email credentials."))
  }

  suspend fun sendEmailVerification(): Result<Unit> = try {
    val user = auth.currentUser ?: throw IllegalStateException("No signed-in user.")
    user.sendEmailVerification().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(mapAuthError(e, "Email/Password", "Could not send verification email."))
  }

  suspend fun sendPasswordReset(email: String): Result<Unit> = try {
    auth.sendPasswordResetEmail(email.trim()).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(mapAuthError(e, "Email/Password", "Could not send password reset email."))
  }

  suspend fun refreshCurrentUser(): Result<AuthSnapshot> = try {
    val user = auth.currentUser ?: throw IllegalStateException("Not signed in.")
    user.reload().await()
    user.getIdToken(true).await()
    val snap = AuthSnapshot.fromUser(auth.currentUser)
      ?: return Result.failure(IllegalStateException("Session expired while refreshing account. Please sign in again."))
    Result.success(snap)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun updateDisplayName(name: String): Result<AuthSnapshot> = try {
    val user = auth.currentUser ?: throw IllegalStateException("Not signed in.")
    user.updateProfile(userProfileChangeRequest { displayName = name.trim() }).await()
    user.reload().await()
    val snap = AuthSnapshot.fromUser(auth.currentUser)
      ?: return Result.failure(IllegalStateException("Profile updated but user session is unavailable. Please sign in."))
    Result.success(snap)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  fun startPhoneOtpVerification(
    context: Context,
    phoneE164: String,
    scope: CoroutineScope,
    resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    onEvent: (PhoneOtpEvent) -> Unit,
  ) {
    val activity = context.findActivity() ?: run {
      onEvent(PhoneOtpEvent.Error("Phone OTP verification requires an Activity screen."))
      return
    }
    val cleaned = SequentialAuthFlow.normalizeIndianPhoneToE164(phoneE164)
    if (cleaned == null) {
      onEvent(PhoneOtpEvent.Error("Enter a valid 10-digit Indian mobile number (e.g. +919876543210)."))
      return
    }

    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
      override fun onVerificationCompleted(credential: PhoneAuthCredential) {
        scope.launch {
          val res = linkOrSignInWithPhone(credential)
          res.fold(
            onSuccess = { onEvent(PhoneOtpEvent.Verified(it)) },
            onFailure = { err ->
              onEvent(
                PhoneOtpEvent.Error(
                  message = err.message ?: "Phone verification failed.",
                  isCollision = err is FirebaseAuthUserCollisionException ||
                    err.message.orEmpty().contains("already linked", ignoreCase = true),
                )
              )
            }
          )
        }
      }

      override fun onVerificationFailed(e: FirebaseException) {
        Log.e("Auth", "Phone OTP failed", e)
        val mapped = mapAuthError(
          e,
          "Phone",
          "SMS OTP failed. Ensure Phone Auth is enabled in Firebase Console."
        )
        onEvent(PhoneOtpEvent.Error(mapped.message ?: "SMS OTP failed."))
      }

      override fun onCodeSent(
        verificationId: String,
        token: PhoneAuthProvider.ForceResendingToken,
      ) {
        onEvent(PhoneOtpEvent.CodeSent(verificationId, token))
      }
    }

    val optionsBuilder = PhoneAuthOptions.newBuilder(auth)
      .setPhoneNumber(cleaned)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(callbacks)

    resendToken?.let { optionsBuilder.setForceResendingToken(it) }
    PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
  }

  suspend fun confirmPhoneOtpCode(
    verificationId: String,
    smsCode: String,
  ): Result<AuthSnapshot> {
    val cleanCode = smsCode.trim()
    if (cleanCode.length != 6 || !cleanCode.all(Char::isDigit)) {
      return Result.failure(IllegalArgumentException("Enter the 6-digit numeric OTP sent to your mobile number."))
    }
    val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
    return linkOrSignInWithPhone(credential)
  }

  /**
   * Safely links a verified phone credential to the signed-in Firebase account.
   * Never silently overwrites or steals another account on collision.
   */
  private suspend fun linkOrSignInWithPhone(credential: PhoneAuthCredential): Result<AuthSnapshot> = try {
    val current = auth.currentUser
    if (current != null) {
      val expectedUid = current.uid
      val alreadyHasPhone = current.providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID }
      if (alreadyHasPhone) {
        current.updatePhoneNumber(credential).await()
      } else {
        current.linkWithCredential(credential).await()
      }
      current.reload().await()
      current.getIdToken(true).await()
      val updated = auth.currentUser
        ?: throw IllegalStateException("Session lost after linking mobile number. Please sign in again.")
      if (updated.uid != expectedUid) {
        throw IllegalStateException("Account mismatch detected during linking. Please sign in again.")
      }
      val snap = AuthSnapshot.fromUser(updated)
        ?: throw IllegalStateException("Session lost after linking mobile number. Please sign in again.")
      Result.success(snap)
    } else {
      val res = auth.signInWithCredential(credential).await()
      val signedInUser = res.user ?: throw IllegalStateException("Phone verification succeeded but user session is empty.")
      signedInUser.reload().await()
      signedInUser.getIdToken(true).await()
      val snap = AuthSnapshot.fromUser(auth.currentUser)
        ?: throw IllegalStateException("Session lost after phone verification. Please sign in again.")
      Result.success(snap)
    }
  } catch (e: CancellationException) {
    throw e
  } catch (e: FirebaseAuthUserCollisionException) {
    Result.failure(
      IllegalStateException(
        "This mobile number is already registered to another Rajveer Cafe account. Switch to Existing Customer Login or use a different mobile number.",
        e,
      )
    )
  } catch (e: Exception) {
    Log.e("Auth", "Phone OTP linking/confirmation failed", e)
    Result.failure(mapAuthError(e, "Phone", "Phone verification failed. Please retry."))
  }

  fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onComplete: () -> Unit = {},
  ) {
    scope.launch {
      withContext(NonCancellable) {
        try {
          credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
          Log.w("Auth", "Failed to clear credential state: ${e.message}")
        } finally {
          auth.signOut()
          onComplete()
        }
      }
    }
  }
}
