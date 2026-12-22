package org.cashero.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cashero.ai.ui.CasheroViewModel
import org.cashero.ai.ui.MainAppScaffold
import org.cashero.ai.ui.theme.CasheroTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CasheroViewModel by viewModels {
        val app = application as CasheroApplication
        CasheroViewModel.Factory(app.repository, app.preferences)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            CasheroTheme(
                darkTheme = state.settings.theme == "dark",
                highContrast = state.settings.highContrast,
                textScale = state.settings.textScale,
            ) {
                MainAppScaffold(state = state, viewModel = viewModel)
            }
        }
    }
}
