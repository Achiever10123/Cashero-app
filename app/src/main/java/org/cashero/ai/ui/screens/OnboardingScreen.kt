package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialCurrency: String,
    initialProfile: String,
    onComplete: (profile: String, currency: String, budgetInput: String) -> Unit,
    onExploreDemo: (currency: String, profile: String) -> Unit,
    onStartWithStatement: (profile: String, currency: String, budgetInput: String) -> Unit = { p, c, b ->
        onComplete(p, c, b)
    },
) {
    val c = CasheroTheme.colors
    var profile by remember { mutableStateOf(initialProfile) }
    var currency by remember { mutableStateOf(SupportedCurrency.fromCode(initialCurrency)) }
    var budget by remember { mutableStateOf("") }
    var currencyMenuOpen by remember { mutableStateOf(false) }

    val quickBudgets = remember(currency.code) { FinanceEngine.quickBudgetPresets(currency.code) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CodexArtBanner(useLogo = true, height = 126.dp)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CodexTag(text = "Quick setup", tint = c.accent)
                Text(
                    text = "Set up your workspace",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Text(
                    text = "Start fast by importing a bank statement, track manually, or explore sample data first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "1. How will you use Cashero?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                ProfileChoiceCard(
                    title = "Personal",
                    description = "Daily spending, monthly budgets, bills, and savings goals.",
                    icon = Icons.Rounded.Person,
                    selected = profile != "freelancer",
                    onClick = { profile = "personal" },
                    modifier = Modifier.testTag("onboarding_profile_0"),
                )
                ProfileChoiceCard(
                    title = "Freelancer",
                    description = "Adds clients, PDF invoices, income tracking, and tax reserve.",
                    icon = Icons.Rounded.Work,
                    selected = profile == "freelancer",
                    onClick = { profile = "freelancer" },
                    modifier = Modifier.testTag("onboarding_profile_1"),
                )
            }

            CodexGroupedCard {
                Text(
                    text = "2. Primary currency",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                ExposedDropdownMenuBox(
                    expanded = currencyMenuOpen,
                    onExpandedChange = { currencyMenuOpen = !currencyMenuOpen },
                ) {
                    OutlinedTextField(
                        value = "${currency.code} (${currency.symbol}) - ${currency.displayName}",
                        onValueChange = {},
                        readOnly = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyMenuOpen) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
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

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "3. Monthly spending limit (optional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Choose a quick preset or enter your own amount.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickBudgets.forEach { preset ->
                        CodexPillChip(
                            text = "${currency.symbol}$preset",
                            selected = budget == preset,
                            onClick = { budget = if (budget == preset) "" else preset },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = budget,
                    onValueChange = { budget = it },
                    shape = RoundedCornerShape(14.dp),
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
                Text(
                    text = "4. Choose how to start",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                CodexPrimaryButton(
                    text = "Import bank statement (recommended)",
                    icon = Icons.Rounded.UploadFile,
                    onClick = { onStartWithStatement(profile, currency.code, budget) },
                    modifier = Modifier.testTag("onboarding_import_statement_button"),
                )
                CodexSoftButton(
                    text = "Start tracking manually",
                    onClick = { onComplete(profile, currency.code, budget) },
                    modifier = Modifier.testTag("onboarding_start_button"),
                )
                CodexSoftButton(
                    text = "Explore sample data first",
                    onClick = { onExploreDemo(currency.code, profile) },
                    modifier = Modifier.testTag("onboarding_demo_button"),
                )
            }
        }
    }
}

@Composable
private fun ProfileChoiceCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) c.cardHigh else c.card,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) c.accent else c.border,
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (selected) c.accent.copy(alpha = 0.14f) else c.cardAlt),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) c.accent else c.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = c.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
