package org.cashero.ai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.IntentCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cashero.ai.data.AuthService
import org.cashero.ai.data.CloudSyncRepository
import org.cashero.ai.data.GUEST_USER_ID
import org.cashero.ai.data.GeminiAiService
import org.cashero.ai.data.configureAppCheck
import org.cashero.ai.data.hasAppCheckDebugTokenExtra
import org.cashero.ai.domain.LegalDocuments
import org.cashero.ai.ui.CasheroViewModel
import org.cashero.ai.ui.MainAppScaffold
import org.cashero.ai.ui.screens.AuthScreen
import org.cashero.ai.ui.screens.PinSetupScreen
import org.cashero.ai.ui.screens.TermsAcceptanceScreen
import org.cashero.ai.ui.theme.CasheroTheme

class MainActivity : FragmentActivity() {

    private var wasPaused = false
    private var pausedAtMillis = 0L
    private var activeViewModel: CasheroViewModel? = null
    private val launchActionFlow = MutableStateFlow<String?>(null)
    private val sharedUrisFlow = MutableStateFlow<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI, ViewModel, or Firebase operations.
        configureAppCheck(this, intent)
        captureLaunchAction(intent)

        enableEdgeToEdge()
        val app = application as CasheroApplication
        val cloudSync = CloudSyncRepository(app.applicationContext)
        val geminiAi = GeminiAiService()

        setContent {
            val loadedSettings by app.preferences.settings.collectAsStateWithLifecycle(
                initialValue = null
            )
            val loadedGuestMode by app.preferences.guestMode.collectAsStateWithLifecycle(
                initialValue = null
            )
            val launchAction by launchActionFlow.collectAsStateWithLifecycle()
            val sharedUris by sharedUrisFlow.collectAsStateWithLifecycle()
            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
            var showSignInOverlay by remember { mutableStateOf(false) }
            var unlockedForNewPinSession by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                    if (auth.currentUser != null) {
                        showSignInOverlay = false
                    }
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            CasheroTheme(
                darkTheme = (loadedSettings?.theme ?: "light") == "dark",
                highContrast = loadedSettings?.highContrast ?: false,
                textScale = loadedSettings?.textScale ?: 1.0f,
            ) {
                val settings = loadedSettings
                val guestMode = loadedGuestMode
                if (settings == null || guestMode == null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = CasheroTheme.colors.bg,
                    ) {}
                } else {
                    val user = currentUser
                    val isGuest = user == null
                    val displayName = user?.displayName?.takeIf { it.isNotBlank() }
                        ?: user?.email?.substringBefore("@")
                        ?: if (isGuest) "Guest (Local)" else null
                    val needsTermsAcceptance = !settings.termsAccepted ||
                        settings.termsAcceptedVersion != LegalDocuments.CURRENT_TERMS_VERSION
                    val needsMandatoryPin = !settings.pinEnabled || settings.pinHash.isBlank()

                    if ((user == null && !guestMode) || (user == null && showSignInOverlay)) {
                        activeViewModel = null
                        AuthScreen(
                            allowSilentSignIn = false,
                            onContinueAsGuest = {
                                showSignInOverlay = false
                                lifecycleScope.launch {
                                    app.preferences.setGuestMode(true)
                                }
                            },
                        )
                    } else if (needsTermsAcceptance) {
                        activeViewModel = null
                        TermsAcceptanceScreen(
                            accountLabel = user?.email?.takeIf { it.isNotBlank() } ?: displayName,
                            onAccept = {
                                lifecycleScope.launch {
                                    app.preferences.acceptTerms(LegalDocuments.CURRENT_TERMS_VERSION)
                                }
                            },
                            onDecline = {
                                showSignInOverlay = false
                                lifecycleScope.launch {
                                    if (user != null) {
                                        AuthService.signOut(app.applicationContext)
                                    }
                                    app.preferences.setGuestMode(false)
                                }
                            },
                        )
                    } else if (needsMandatoryPin) {
                        activeViewModel = null
                        PinSetupScreen(
                            onPinCreated = { hash, salt, enableBio ->
                                unlockedForNewPinSession = true
                                withContext(NonCancellable) {
                                    app.preferences.savePin(hash, salt, biometricEnabled = enableBio)
                                }
                            },
                        )
                    } else {
                        val uid = user?.uid ?: GUEST_USER_ID
                        val isEmailPassword = AuthService.isEmailPasswordUser(user)
                        val photoUrl = user?.photoUrl?.toString()
                        key(uid) {
                            val vm: CasheroViewModel = viewModel(
                                key = uid,
                                factory = CasheroViewModel.Factory(
                                    repository = app.repository,
                                    preferences = app.preferences,
                                    appContext = app.applicationContext,
                                    userId = uid,
                                    userDisplayName = displayName,
                                    userEmail = user?.email,
                                    userPhotoUrl = photoUrl,
                                    isEmailPasswordUser = isEmailPassword,
                                    isGuest = isGuest,
                                    startUnlocked = unlockedForNewPinSession,
                                    cloudSync = cloudSync,
                                    geminiAi = geminiAi,
                                )
                            )
                            activeViewModel = vm
                            val state by vm.uiState.collectAsStateWithLifecycle()
                            MainAppScaffold(
                                state = state,
                                viewModel = vm,
                                launchAction = launchAction,
                                onLaunchActionHandled = { launchActionFlow.value = null },
                                sharedImportUris = sharedUris,
                                onSharedImportUrisHandled = { sharedUrisFlow.value = emptyList() },
                                onRequestSignIn = { showSignInOverlay = true },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (hasAppCheckDebugTokenExtra(intent)) {
            configureAppCheck(this, intent)
        }
        captureLaunchAction(intent)
    }

    private fun captureLaunchAction(intent: Intent?) {
        val action = intent?.action ?: return
        when {
            action.startsWith("org.cashero.ai.ACTION_") -> {
                launchActionFlow.value = action
            }
            action == Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (uri != null) {
                    sharedUrisFlow.value = listOf(uri)
                }
            }
            action == Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    .orEmpty()
                if (uris.isNotEmpty()) {
                    sharedUrisFlow.value = uris
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (!isChangingConfigurations) {
            wasPaused = true
            pausedAtMillis = System.currentTimeMillis()
        }
    }

    override fun onResume() {
        super.onResume()
        if (wasPaused && !isChangingConfigurations) {
            wasPaused = false
            val vm = activeViewModel
            if (vm != null) {
                val elapsedMs = System.currentTimeMillis() - pausedAtMillis
                vm.onAppResumedAfter(elapsedMs)
                vm.refreshDailyQuote()
            }
        }
    }
}
