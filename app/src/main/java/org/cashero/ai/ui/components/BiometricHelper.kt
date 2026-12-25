package org.cashero.ai.ui.components

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricCapability {
    READY,
    NONE_ENROLLED,
    UNAVAILABLE,
}

object BiometricHelper {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

    fun checkCapability(context: Context): BiometricCapability {
        return try {
            when (BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS)) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.READY
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NONE_ENROLLED
                else -> BiometricCapability.UNAVAILABLE
            }
        } catch (_: Exception) {
            BiometricCapability.UNAVAILABLE
        }
    }

    fun statusMessage(capability: BiometricCapability): String = when (capability) {
        BiometricCapability.READY -> "Fingerprint and face unlock are ready on this device."
        BiometricCapability.NONE_ENROLLED -> "Enroll a fingerprint or face in Android Settings to enable biometric unlock."
        BiometricCapability.UNAVAILABLE -> "Biometric hardware is unavailable on this device. Use your 4-digit PIN."
    }

    fun showPrompt(
        context: Context,
        title: String,
        subtitle: String,
        negativeButtonText: String = "Use PIN",
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        val activity = findFragmentActivity(context)
        if (activity == null) {
            onError("Biometric prompt is unavailable on this screen.")
            return
        }
        if (checkCapability(context) != BiometricCapability.READY) {
            onError(statusMessage(checkCapability(context)))
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }

    private fun findFragmentActivity(context: Context): FragmentActivity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return current
            current = current.baseContext
        }
        return null
    }
}
