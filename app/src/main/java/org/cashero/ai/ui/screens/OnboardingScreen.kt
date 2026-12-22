package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.R
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.components.CasheroCard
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
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_cashero_logo_1797949210738),
                contentDescription = stringResource(R.string.cd_app_logo),
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Welcome to Cashero AI",
                style = MaterialTheme.typography.headlineLarge,
                color = CasheroTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Track expenses, analyze patterns, and manage freelance cash flow — privately on your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = CasheroTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(24.dp))

            CasheroCard(contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "HOW WILL YOU USE CASHERO?",
                    style = MaterialTheme.typography.labelMedium,
                    color = CasheroTheme.colors.textMuted,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileChoiceCard(
                        title = "Personal",
                        subtitle = "Everyday budget",
                        icon = Icons.Rounded.Person,
                        selected = profile == "personal",
                        onClick = { profile = "personal" },
                        modifier = Modifier.weight(1f).testTag("onboarding_personal_card")
                    )
                    ProfileChoiceCard(
                        title = "Freelancer",
                        subtitle = "Clients & invoices",
                        icon = Icons.Rounded.Work,
                        selected = profile == "freelancer",
                        onClick = { profile = "freelancer" },
                        modifier = Modifier.weight(1f).testTag("onboarding_freelancer_card")
                    )
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = "PRIMARY CURRENCY",
                    style = MaterialTheme.typography.labelMedium,
                    color = CasheroTheme.colors.textMuted,
                )
                Spacer(Modifier.height(8.dp))
                ExposedDropdownMenuBox(
                    expanded = currencyMenuOpen,
                    onExpandedChange = { currencyMenuOpen = !currencyMenuOpen }
                ) {
                    OutlinedTextField(
                        value = "${currency.flag}  ${currency.code} — ${currency.displayName}",
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyMenuOpen) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("onboarding_currency_picker")
                    )
                    ExposedDropdownMenu(
                        expanded = currencyMenuOpen,
                        onDismissRequest = { currencyMenuOpen = false }
                    ) {
                        SupportedCurrency.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text("${option.flag}  ${option.code} — ${option.displayName}") },
                                onClick = {
                                    currency = option
                                    currencyMenuOpen = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = budget,
                    onValueChange = { budget = it },
                    label = { Text("Monthly spending budget (optional)") },
                    prefix = { Text("${currency.symbol} ") },
                    placeholder = { Text("e.g. 2000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_budget_input")
                )
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onComplete(profile, currency.code, budget) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_start_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Start Tracking", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { onExploreDemo(currency.code, profile) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("onboarding_demo_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Explore Demo Mode")
            }
        }
    }
}

@Composable
private fun ProfileChoiceCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CasheroTheme.colors.accent.copy(alpha = 0.14f) else CasheroTheme.colors.cardAlt,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) CasheroTheme.colors.accent else CasheroTheme.colors.border
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) CasheroTheme.colors.accent else CasheroTheme.colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = CasheroTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
        }
    }
}
