package org.cashero.ai.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cashero.ai.data.ExchangeRateService
import org.cashero.ai.data.ReceiptScanResult
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.domain.WalletType
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexDatePickerDialog
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddSheet(
    currencyCode: String,
    existingExpenses: List<Expense>,
    incomeStreams: List<IncomeStream>,
    projects: List<Project>,
    startWithScan: Boolean = false,
    onScanReceipt: suspend (Bitmap) -> Result<ReceiptScanResult>,
    onDismiss: () -> Unit,
    onAddExpense: (
        amountInput: String,
        category: String,
        date: String,
        note: String,
        tagsRaw: String,
        recurringFrequency: String,
        incomeStreamId: String?,
        projectId: String?,
        wallet: String,
        splitParticipants: String,
        splitOwedMinor: Long,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val baseCurrency = SupportedCurrency.fromCode(currencyCode)

    // Codex order: 0 = Manual, 1 = Smart entry, 2 = Scan
    var tabIndex by remember { mutableIntStateOf(if (startWithScan) 2 else 0) }
    var reviewing by remember { mutableStateOf(false) }
    var showFxPanel by remember { mutableStateOf(false) }
    var showSplitPanel by remember { mutableStateOf(false) }
    var showRepeatPanel by remember { mutableStateOf(false) }

    var nlpText by remember { mutableStateOf("") }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var amount by remember { mutableStateOf("") }
    var entryCurrencyCode by remember { mutableStateOf(baseCurrency.code) }
    var entryCurrMenuOpen by remember { mutableStateOf(false) }
    var fxRates by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var fxLoading by remember { mutableStateOf(false) }
    var fxFailed by remember { mutableStateOf(false) }
    var fxRetryKey by remember { mutableIntStateOf(0) }

    var splitEnabled by remember { mutableStateOf(false) }
    var splitCount by remember { mutableIntStateOf(2) }
    var splitParticipants by remember { mutableStateOf("") }

    var category by remember { mutableStateOf(ExpenseCategory.FOOD.label) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var wallet by remember { mutableStateOf(WalletType.CASH.label) }
    var walletMenuOpen by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(MoneyUtils.todayIso()) }
    var note by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var recurring by remember { mutableStateOf("") }
    var selectedStreamId by remember { mutableStateOf<String?>(null) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var projectMenuOpen by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    var scanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val entryCurrency = SupportedCurrency.fromCode(entryCurrencyCode)

    LaunchedEffect(entryCurrencyCode, baseCurrency.code, fxRetryKey) {
        if (entryCurrencyCode != baseCurrency.code && (fxRates.isEmpty() || fxRetryKey > 0)) {
            fxLoading = true
            fxFailed = false
            val res = ExchangeRateService.fetchRates(baseCurrency.code)
            if (res.isSuccess) {
                fxRates = res.getOrDefault(emptyMap())
                fxFailed = false
            } else {
                fxRates = emptyMap()
                fxFailed = true
            }
            fxLoading = false
        }
    }

    val isForeignCurrency = entryCurrencyCode != baseCurrency.code
    val liveRate: Double? = remember(entryCurrencyCode, baseCurrency.code, fxRates) {
        if (!isForeignCurrency) 1.0
        else ExchangeRateService.rateBetween(entryCurrencyCode, baseCurrency.code, baseCurrency.code, fxRates)
    }

    val rawInputMinor = remember(amount, entryCurrencyCode) {
        MoneyUtils.toMinorUnits(amount, entryCurrencyCode)
    }
    val convertedMinor = remember(rawInputMinor, entryCurrencyCode, baseCurrency.code, liveRate) {
        val raw = rawInputMinor ?: return@remember null
        val rate = liveRate ?: return@remember null
        MoneyUtils.convertMinor(raw, entryCurrencyCode, baseCurrency.code, rate)
    }
    val finalShareMinor = remember(convertedMinor, splitEnabled, splitCount) {
        val base = convertedMinor ?: return@remember null
        if (splitEnabled && splitCount > 1) (base.toDouble() / splitCount.toDouble()).roundToLong() else base
    }
    val learnedSuggestion = remember(note, existingExpenses) {
        FinanceEngine.getLearnedCategorySuggestion(existingExpenses, note)
    }

    fun proceedToReview() {
        inlineError = null
        if (rawInputMinor == null || rawInputMinor <= 0L) {
            inlineError = "Enter an amount above zero."
            return
        }
        if (isForeignCurrency && (liveRate == null || fxLoading)) {
            inlineError = "Wait for a verified rate or switch back to ${baseCurrency.code}."
            return
        }
        reviewing = true
    }

    fun submitFinalExpense() {
        val saveMinor = finalShareMinor ?: return
        val submitAmount = if (isForeignCurrency || splitEnabled) {
            MoneyUtils.minorToPlainInput(saveMinor, baseCurrency.code)
        } else amount
        val submitNote = buildString {
            append(note.trim())
            if (isForeignCurrency) {
                if (isNotEmpty()) append(" ")
                append("(${entryCurrency.symbol}${amount.trim()} $entryCurrencyCode)")
            }
            if (splitEnabled && splitCount > 1) {
                if (isNotEmpty()) append(" · ")
                append("Split 1/$splitCount")
            }
        }
        val submitTags = if (splitEnabled && !tags.contains("split", ignoreCase = true)) {
            if (tags.isBlank()) "split" else "$tags, split"
        } else tags
        val owedMinor = if (splitEnabled && splitCount > 1 && convertedMinor != null) {
            (convertedMinor - saveMinor).coerceAtLeast(0L)
        } else 0L
        onAddExpense(
            submitAmount,
            category,
            date,
            submitNote,
            submitTags,
            recurring,
            selectedStreamId,
            selectedProjectId,
            wallet,
            if (splitEnabled) splitParticipants.trim() else "",
            owedMinor,
        )
        onDismiss()
    }

    fun processBitmap(bitmap: Bitmap) {
        scanning = true
        scanError = null
        scope.launch {
            val res = onScanReceipt(bitmap)
            scanning = false
            res.onSuccess { r ->
                entryCurrencyCode = SupportedCurrency.fromCode(r.currency).code
                if (r.amountMinor > 0L) {
                    amount = MoneyUtils.minorToPlainInput(r.amountMinor, entryCurrencyCode)
                }
                category = r.category
                date = r.date
                note = r.note
                if (r.amountMinor > 0L) {
                    reviewing = true
                } else {
                    tabIndex = 0
                }
            }.onFailure { err ->
                scanError = err.message ?: "We could not read the receipt clearly. Try a sharper photo or enter it manually."
            }
        }
    }

    fun decodeUriToBitmap(uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCaptureUri
        if (ok && uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeUriToBitmap(uri) }
                if (bmp != null) processBitmap(bmp)
                else scanError = "Could not load captured photo."
            }
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = File(context.cacheDir, "captures").apply { mkdirs() }
            val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCaptureUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure { scanError = "Unable to open camera." }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) launchCameraCapture()
        else scanError = "Camera permission denied. You can still pick a photo from Gallery."
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeUriToBitmap(uri) }
                if (bmp != null) processBitmap(bmp)
                else scanError = "Could not load selected image."
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                voiceError = null
                nlpText = spoken
                val parsed = IntelligenceEngine.parseQuickAddNlp(spoken, baseCurrency.code)
                if (parsed.amountMinor != null && parsed.amountMinor > 0L) {
                    entryCurrencyCode = baseCurrency.code
                    amount = MoneyUtils.minorToPlainInput(parsed.amountMinor, baseCurrency.code)
                    category = parsed.category
                    note = parsed.note
                    date = parsed.date
                    tags = parsed.tags.joinToString(", ")
                    reviewing = true
                }
            }
        }
    }

    fun launchVoiceInput() {
        runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Say e.g. spent 2500 on lunch")
            }
            voiceLauncher.launch(intent)
        }.onFailure { voiceError = "Voice recognition is unavailable on this device." }
    }

    if (showDatePicker) {
        CodexDatePickerDialog(
            initialIsoDate = date,
            onDateSelected = { date = it },
            onDismiss = { showDatePicker = false },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CasheroTheme.colors.bg,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            // Minimal Codex header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        reviewing -> "Check expense"
                        isForeignCurrency && liveRate == null && !fxLoading -> "Rate unavailable"
                        else -> "Quick Add"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CasheroTheme.colors.textSecondary)
                }
            }

            if (reviewing) {
                val saveMinor = finalShareMinor ?: 0L
                val formattedSave = MoneyUtils.formatMinor(saveMinor, baseCurrency.code)
                CodexHeroCard(
                    eyebrow = "You're recording",
                    primaryValue = formattedSave,
                    subtitle = note.ifBlank { category },
                )
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    CodexLineRow(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Transaction date",
                        subtitle = date,
                        badgeTone = CodexBadgeTone.MINT,
                        showDividerBelow = true,
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "Category and wallet",
                        subtitle = "$category · $wallet",
                        badgeTone = CodexBadgeTone.PEACH,
                        showDividerBelow = isForeignCurrency || splitEnabled || recurring.isNotBlank(),
                    )
                    if (isForeignCurrency && liveRate != null) {
                        CodexLineRow(
                            icon = Icons.Rounded.CurrencyExchange,
                            title = "Converted from $entryCurrencyCode",
                            subtitle = "${entryCurrency.symbol}${amount.trim()} at rate ${"%.4f".format(liveRate)}",
                            badgeTone = CodexBadgeTone.LAVENDER,
                            showDividerBelow = splitEnabled || recurring.isNotBlank(),
                        )
                    }
                    if (splitEnabled && convertedMinor != null) {
                        val owed = (convertedMinor - saveMinor).coerceAtLeast(0L)
                        CodexLineRow(
                            icon = Icons.Rounded.Group,
                            title = "Split $splitCount ways",
                            subtitle = "Total ${MoneyUtils.formatMinor(convertedMinor, baseCurrency.code)} · Owed ${MoneyUtils.formatMinor(owed, baseCurrency.code)}",
                            badgeTone = CodexBadgeTone.LAVENDER,
                            showDividerBelow = recurring.isNotBlank(),
                        )
                    }
                    if (recurring.isNotBlank()) {
                        CodexLineRow(
                            icon = Icons.Rounded.Repeat,
                            title = "Repeats $recurring",
                            subtitle = "Added to your recurring bills",
                            badgeTone = CodexBadgeTone.MINT,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexPrimaryButton(
                        text = "Save $formattedSave",
                        onClick = { submitFinalExpense() },
                        modifier = Modifier.testTag("quick_add_submit_btn"),
                    )
                    CodexSoftButton(
                        text = "Edit amount",
                        onClick = { reviewing = false },
                    )
                }
                return@Column
            }

            // Dedicated FX unavailable recovery view matching Codex page 86
            if (isForeignCurrency && liveRate == null && !fxLoading && rawInputMinor != null && rawInputMinor > 0L) {
                CodexHeroCard(
                    eyebrow = "Receipt amount",
                    primaryValue = MoneyUtils.formatMinor(rawInputMinor, entryCurrencyCode),
                    subtitle = "$entryCurrencyCode to ${baseCurrency.code}",
                )
                CodexHintBox(
                    text = "Rate unavailable. No ${baseCurrency.code} value has been calculated so we never assume a 1:1 rate.",
                    isWarning = true,
                )
                Text(
                    text = "Use the exact debit shown by your bank if you have it, or retry once connected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CasheroTheme.colors.textSecondary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexPrimaryButton(
                        text = "Enter ${baseCurrency.code} amount",
                        onClick = {
                            entryCurrencyCode = baseCurrency.code
                            amount = ""
                            showFxPanel = false
                        },
                    )
                    CodexSoftButton(
                        text = "Retry exchange rate",
                        onClick = { fxRetryKey += 1 },
                    )
                }
                return@Column
            }

            CodexSegmentedControl(
                options = listOf("Manual", "Smart entry", "Scan"),
                selectedIndex = tabIndex,
                onSelect = {
                    tabIndex = it
                    inlineError = null
                },
                testTagPrefix = "quick_add_tab",
            )

            when (tabIndex) {
                0 -> {
                    CodexGroupedCard {
                        Text(
                            text = "Amount (${entryCurrency.code})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = amount,
                            onValueChange = {
                                amount = it
                                inlineError = null
                            },
                            prefix = {
                                Text(
                                    "${entryCurrency.symbol} ",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CasheroTheme.colors.textPrimary,
                                )
                            },
                            placeholder = { Text("0.00", fontSize = 24.sp) },
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 27.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            shape = RoundedCornerShape(13.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_add_amount_input"),
                        )

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Description",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            placeholder = { Text("Lunch, taxi, groceries") },
                            shape = RoundedCornerShape(13.dp),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_add_note_input"),
                        )

                        if (learnedSuggestion != null && learnedSuggestion.category != category) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Suggested: ${learnedSuggestion.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.accent,
                                )
                                TextButton(onClick = { category = learnedSuggestion.category }) {
                                    Text("Use", color = CasheroTheme.colors.accent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            ExposedDropdownMenuBox(
                                expanded = categoryMenuOpen,
                                onExpandedChange = { categoryMenuOpen = !categoryMenuOpen },
                                modifier = Modifier.weight(1f),
                            ) {
                                OutlinedTextField(
                                    value = category.substringBefore(" &"),
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Category") },
                                    shape = RoundedCornerShape(13.dp),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryMenuOpen) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(categoryMenuOpen, { categoryMenuOpen = false }) {
                                    ExpenseCategory.entries.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(cat.label) },
                                            onClick = {
                                                category = cat.label
                                                categoryMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                            ExposedDropdownMenuBox(
                                expanded = walletMenuOpen,
                                onExpandedChange = { walletMenuOpen = !walletMenuOpen },
                                modifier = Modifier.weight(1f),
                            ) {
                                OutlinedTextField(
                                    value = wallet,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Wallet") },
                                    shape = RoundedCornerShape(13.dp),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(walletMenuOpen) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(walletMenuOpen, { walletMenuOpen = false }) {
                                    WalletType.entries.forEach { w ->
                                        DropdownMenuItem(
                                            text = { Text(w.label) },
                                            onClick = {
                                                wallet = w.label
                                                walletMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                shape = RoundedCornerShape(13.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(date)
                            }
                            OutlinedTextField(
                                value = tags,
                                onValueChange = { tags = it },
                                label = { Text("Tags") },
                                placeholder = { Text("work") },
                                shape = RoundedCornerShape(13.dp),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Codex .tools pill chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CodexPillChip(
                            text = if (splitEnabled) "Split $splitCount ways" else "Split bill",
                            selected = showSplitPanel || splitEnabled,
                            icon = Icons.Rounded.Group,
                            onClick = { showSplitPanel = !showSplitPanel },
                        )
                        CodexPillChip(
                            text = if (isForeignCurrency) entryCurrencyCode else "Change currency",
                            selected = showFxPanel || isForeignCurrency,
                            icon = Icons.Rounded.CurrencyExchange,
                            onClick = { showFxPanel = !showFxPanel },
                        )
                        CodexPillChip(
                            text = if (recurring.isNotBlank()) recurring.replaceFirstChar { it.uppercase() } else "Repeat",
                            selected = showRepeatPanel || recurring.isNotBlank(),
                            icon = Icons.Rounded.Repeat,
                            onClick = { showRepeatPanel = !showRepeatPanel },
                        )
                    }

                    if (showFxPanel) {
                        CodexGroupedCard {
                            ExposedDropdownMenuBox(
                                expanded = entryCurrMenuOpen,
                                onExpandedChange = { entryCurrMenuOpen = !entryCurrMenuOpen },
                            ) {
                                OutlinedTextField(
                                    value = "${entryCurrency.code} (${entryCurrency.symbol}) - ${entryCurrency.displayName}",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Receipt currency") },
                                    shape = RoundedCornerShape(13.dp),
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(entryCurrMenuOpen) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(entryCurrMenuOpen, { entryCurrMenuOpen = false }) {
                                    SupportedCurrency.entries.forEach { opt ->
                                        DropdownMenuItem(
                                            text = { Text("${opt.code} (${opt.symbol}) - ${opt.displayName}") },
                                            onClick = {
                                                entryCurrencyCode = opt.code
                                                entryCurrMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                            if (isForeignCurrency) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        fxLoading -> "Checking live $entryCurrencyCode to ${baseCurrency.code} rate..."
                                        liveRate == null || fxFailed -> "Rate unavailable. Save is paused until verified."
                                        convertedMinor != null -> "Converted: ${MoneyUtils.formatMinor(convertedMinor, baseCurrency.code)} (rate ${"%.4f".format(liveRate)})"
                                        else -> "Verified rate loaded (${"%.4f".format(liveRate)})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (liveRate == null && !fxLoading) CasheroTheme.colors.red else CasheroTheme.colors.accent,
                                )
                            }
                        }
                    }

                    if (showSplitPanel) {
                        CodexGroupedCard {
                            Text(
                                text = "Split this bill",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !splitEnabled,
                                    onClick = { splitEnabled = false },
                                    label = { Text("No split") },
                                )
                                listOf(2, 3, 4, 5, 6).forEach { n ->
                                    FilterChip(
                                        selected = splitEnabled && splitCount == n,
                                        onClick = {
                                            splitEnabled = true
                                            splitCount = n
                                        },
                                        label = { Text("$n ways") },
                                    )
                                }
                            }
                            if (splitEnabled) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = splitParticipants,
                                    onValueChange = { splitParticipants = it },
                                    label = { Text("Who owes you? (optional)") },
                                    placeholder = { Text("Alex, Sam") },
                                    shape = RoundedCornerShape(13.dp),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (finalShareMinor != null && convertedMinor != null) {
                                    Spacer(Modifier.height(8.dp))
                                    val owedMinor = (convertedMinor - finalShareMinor).coerceAtLeast(0L)
                                    CodexHintBox(
                                        text = "Your share: ${MoneyUtils.formatMinor(finalShareMinor, baseCurrency.code)} · Owed to you: ${MoneyUtils.formatMinor(owedMinor, baseCurrency.code)}. Marking paid settles all shares together.",
                                    )
                                }
                            }
                        }
                    }

                    if (showRepeatPanel) {
                        CodexGroupedCard {
                            Text(
                                text = "Repeat schedule",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("" to "One-time", "monthly" to "Monthly", "weekly" to "Weekly", "yearly" to "Yearly").forEach { (value, label) ->
                                    FilterChip(
                                        selected = recurring == value,
                                        onClick = { recurring = value },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            if (projects.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                val activeProjects = projects.filter { !it.archived }
                                val selectedProjName = activeProjects.firstOrNull { it.id == selectedProjectId }?.name ?: "No project"
                                ExposedDropdownMenuBox(
                                    expanded = projectMenuOpen,
                                    onExpandedChange = { projectMenuOpen = !projectMenuOpen },
                                ) {
                                    OutlinedTextField(
                                        value = selectedProjName,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Project (optional)") },
                                        shape = RoundedCornerShape(13.dp),
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(projectMenuOpen) },
                                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                    )
                                    ExposedDropdownMenu(projectMenuOpen, { projectMenuOpen = false }) {
                                        DropdownMenuItem(text = { Text("No project") }, onClick = { selectedProjectId = null; projectMenuOpen = false })
                                        activeProjects.forEach { proj ->
                                            DropdownMenuItem(text = { Text(proj.name) }, onClick = { selectedProjectId = proj.id; projectMenuOpen = false })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    inlineError?.let {
                        CodexHintBox(text = it, isWarning = true)
                    }

                    CodexPrimaryButton(
                        text = "Review expense",
                        onClick = { proceedToReview() },
                        modifier = Modifier.testTag("quick_add_review_btn"),
                    )
                }

                1 -> {
                    CodexGroupedCard {
                        Text(
                            text = "Describe your expense",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = nlpText,
                                onValueChange = { nlpText = it },
                                placeholder = { Text("Spent 2500 on lunch") },
                                shape = RoundedCornerShape(13.dp),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_add_nlp_input"),
                            )
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = CasheroTheme.colors.cardHigh,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("quick_add_voice_btn"),
                            ) {
                                IconButton(onClick = { launchVoiceInput() }) {
                                    Icon(
                                        Icons.Rounded.Mic,
                                        contentDescription = "Speak expense",
                                        tint = CasheroTheme.colors.accent,
                                    )
                                }
                            }
                        }
                        voiceError?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.red)
                        }
                    }

                    CodexHintBox(text = "Check the full amount on the review screen before saving.")

                    inlineError?.let {
                        CodexHintBox(text = it, isWarning = true)
                    }

                    CodexPrimaryButton(
                        text = "Preview amount",
                        enabled = nlpText.isNotBlank(),
                        onClick = {
                            val parsed = IntelligenceEngine.parseQuickAddNlp(nlpText, baseCurrency.code)
                            if (parsed.amountMinor != null && parsed.amountMinor > 0L) {
                                entryCurrencyCode = baseCurrency.code
                                amount = MoneyUtils.minorToPlainInput(parsed.amountMinor, baseCurrency.code)
                                category = parsed.category
                                note = parsed.note
                                date = parsed.date
                                tags = parsed.tags.joinToString(", ")
                                inlineError = null
                                reviewing = true
                            } else {
                                inlineError = "Include a positive amount, such as: Spent 2500 on lunch."
                            }
                        },
                        modifier = Modifier.testTag("quick_add_parse_btn"),
                    )
                }

                2 -> {
                    CodexArtBanner(icon = Icons.Rounded.DocumentScanner, height = 148.dp)
                    if (scanning) {
                        CodexHintBox(text = "Reading receipt with Gemini Vision...")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(color = CasheroTheme.colors.accent)
                        }
                    } else if (scanError != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Receipt unreadable",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Text(
                                text = scanError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = CasheroTheme.colors.textSecondary,
                            )
                        }
                        CodexPrimaryButton(
                            text = "Enter manually",
                            onClick = {
                                scanError = null
                                tabIndex = 0
                            },
                        )
                        CodexSoftButton(
                            text = "Try another photo",
                            onClick = {
                                scanError = null
                                galleryPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Capture the entire receipt",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Text(
                                text = "Include the merchant, date, and total. You will review the result before anything is saved.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CasheroTheme.colors.textSecondary,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CodexPrimaryButton(
                                text = "Take photo",
                                icon = Icons.Rounded.CameraAlt,
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.CAMERA,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) launchCameraCapture()
                                    else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                modifier = Modifier.testTag("scan_camera_btn"),
                            )
                            CodexSoftButton(
                                text = "Choose from gallery",
                                icon = Icons.Rounded.PhotoLibrary,
                                onClick = {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.testTag("scan_gallery_btn"),
                            )
                        }
                    }
                }
            }
        }
    }
}
