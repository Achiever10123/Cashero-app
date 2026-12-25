package org.cashero.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    initialCurrency: String,
    initialProfile: String,
    onComplete: (profile: String, currency: String, budgetInput: String) -> Unit,
    onExploreDemo: (currency: String, profile: String) -> Unit,
) {
    var profile by remember { mutableStateOf(initialProfile) }
    var currency by remember { mutableStateOf(SupportedCurrency.fromCode(initialCurrency)) }
    var budget by remember { mutableStateOf("") }
    var currencyMenuOpen by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CasheroTheme.colors.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CodexArtBanner(useLogo = true, height = 136.dp)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Make Cashero yours",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Text(
                    text = "Choose how you track money and set a base currency. You can change any of this later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CasheroTheme.colors.textSecondary,
                )
            }

            CodexSegmentedControl(
                options = listOf("Personal", "Freelancer"),
                selectedIndex = if (profile == "freelancer") 1 else 0,
                onSelect = { idx -> profile = if (idx == 1) "freelancer" else "personal" },
                testTagPrefix = "onboarding_profile",
            )

            CodexHintBox(
                text = if (profile == "freelancer") {
                    "Freelancer mode adds invoices, clients, projects, tax reserves, and emergency fund tracking."
                } else {
                    "Personal mode focuses on everyday expenses, monthly limits, savings goals, and recurring bills."
                },
            )

            CodexGroupedCard {
                Text(
                    text = "Primary currency",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                ExposedDropdownMenuBox(
                    expanded = currencyMenuOpen,
                    onExpandedChange = { currencyMenuOpen = !currencyMenuOpen },
                ) {
                    OutlinedTextField(
                        value = "${currency.code} (${currency.symbol}) - ${currency.displayName}",
                        onValueChange = {},
                        readOnly = true,
                        shape = RoundedCornerShape(13.dp),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyMenuOpen) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("onboarding_currency_picker"),
                    )
                    ExposedDropdownMenu(
                        expanded = currencyMenuOpen,
                        onDismissRequest = { currencyMenuOpen = false },
                    ) {
                        SupportedCurrency.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text("${option.code} (${option.symbol}) - ${option.displayName}") },
                                onClick = {
                                    currency = option
                                    currencyMenuOpen = false
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Monthly spending limit (optional)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = budget,
                    onValueChange = { budget = it },
                    shape = RoundedCornerShape(13.dp),
                    prefix = { Text("${currency.symbol} ") },
                    placeholder = { Text("Skip for now") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_budget_input"),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CodexPrimaryButton(
                    text = "Start tracking",
                    onClick = { onComplete(profile, currency.code, budget) },
                    modifier = Modifier.testTag("onboarding_start_button"),
                )
                CodexSoftButton(
                    text = "Explore demo data",
                    onClick = { onExploreDemo(currency.code, profile) },
                    modifier = Modifier.testTag("onboarding_demo_button"),
                )
            }
        }
    }
}
