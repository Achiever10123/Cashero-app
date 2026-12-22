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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import org.cashero.ai.ui.theme.CasheroTheme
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
    var tabIndex by remember { mutableIntStateOf(if (startWithScan) 2 else 0) }

    var nlpText by remember { mutableStateOf("") }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var amount by remember { mutableStateOf("") }
    var entryCurrencyCode by remember { mutableStateOf(baseCurrency.code) }
    var entryCurrMenuOpen by remember { mutableStateOf(false) }
    var fxRates by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var fxLoading by remember { mutableStateOf(false) }

    var splitEnabled by remember { mutableStateOf(false) }
    var splitCount by remember { mutableIntStateOf(2) }
    var splitParticipants by remember { mutableStateOf("") }

    var category by remember { mutableStateOf(ExpenseCategory.FOOD.label) }
    var wallet by remember { mutableStateOf(WalletType.CASH.label) }
    var date by remember { mutableStateOf(MoneyUtils.todayIso()) }
    var note by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var recurring by remember { mutableStateOf("") }
    var selectedStreamId by remember { mutableStateOf<String?>(null) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var projectMenuOpen by remember { mutableStateOf(false) }

    var scanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var scanSuccess by remember { mutableStateOf<String?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val entryCurrency = SupportedCurrency.fromCode(entryCurrencyCode)

    LaunchedEffect(entryCurrencyCode, baseCurrency.code) {
        if (entryCurrencyCode != baseCurrency.code && fxRates.isEmpty()) {
            fxLoading = true
            fxRates = ExchangeRateService.fetchRates(baseCurrency.code).getOrDefault(emptyMap())
            fxLoading = false
        }
    }

    val liveRate = remember(entryCurrencyCode, baseCurrency.code, fxRates) {
        ExchangeRateService.rateBetween(entryCurrencyCode, baseCurrency.code, baseCurrency.code, fxRates) ?: 1.0
    }

    val convertedMinor = remember(amount, entryCurrencyCode, baseCurrency.code, liveRate) {
        val rawMinor = MoneyUtils.toMinorUnits(amount, entryCurrencyCode) ?: return@remember null
        MoneyUtils.convertMinor(rawMinor, entryCurrencyCode, baseCurrency.code, liveRate)
    }

    val finalShareMinor = remember(convertedMinor, splitEnabled, splitCount) {
        val base = convertedMinor ?: return@remember null
        if (splitEnabled && splitCount > 1) (base.toDouble() / splitCount.toDouble()).roundToLong() else base
    }

    fun processBitmap(bitmap: Bitmap) {
        scanning = true
        scanError = null
        scanSuccess = null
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
                scanSuccess = "Scanned ${r.merchant.ifBlank { "receipt" }} (${MoneyUtils.formatMinor(r.amountMinor, entryCurrencyCode)}) — review & save."
                tabIndex = 1
            }.onFailure { err ->
                scanError = err.message ?: "Failed to scan receipt. Try a clearer photo."
            }
        }
    }

    fun decodeUriToBitmap(uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull()

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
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
        }.onFailure {
            scanError = "Unable to open camera."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
        else scanError = "Camera permission denied. You can still pick a receipt from Gallery."
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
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
        ActivityResultContracts.StartActivityForResult()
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
                if (parsed.amountMinor != null) {
                    entryCurrencyCode = baseCurrency.code
                    amount = MoneyUtils.minorToPlainInput(parsed.amountMinor, baseCurrency.code)
                }
                category = parsed.category
                note = parsed.note
                date = parsed.date
                tags = parsed.tags.joinToString(", ")
            }
        }
    }

    fun launchVoiceInput() {
        runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Say e.g. spent 24 on lunch yesterday")
            }
            voiceLauncher.launch(intent)
        }.onFailure {
            voiceError = "Voice recognition is unavailable on this device."
        }
    }

    val learnedSuggestion = remember(note, existingExpenses) {
        FinanceEngine.getLearnedCategorySuggestion(existingExpenses, note)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CasheroTheme.colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = CasheroTheme.colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Quick Add Expense",
                        style = MaterialTheme.typography.titleLarge,
                        color = CasheroTheme.colors.textPrimary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CasheroTheme.colors.textMuted)
                }
            }

            Spacer(Modifier.height(8.dp))
            TabRow(
                selectedTabIndex = tabIndex,
                containerColor = CasheroTheme.colors.cardAlt,
                contentColor = CasheroTheme.colors.accent,
            ) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Smart Parse") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Manual") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Scan AI") })
            }

            Spacer(Modifier.height(14.dp))

            scanSuccess?.let {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CasheroTheme.colors.green.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.green, modifier = Modifier.padding(10.dp))
                }
                Spacer(Modifier.height(10.dp))
            }

            if (tabIndex == 2) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CasheroTheme.colors.cardAlt,
                    border = BorderStroke(1.dp, CasheroTheme.colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Scan a receipt or invoice with Gemini Vision to auto-fill vendor, total, currency, date, and category.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary,
                        )
                        if (scanning) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = CasheroTheme.colors.accent)
                            Text("Reading receipt…", style = MaterialTheme.typography.labelMedium, color = CasheroTheme.colors.accent)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) launchCameraCapture()
                                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    modifier = Modifier.weight(1f).testTag("scan_camera_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Camera")
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("scan_gallery_btn"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Gallery")
                                }
                            }
                        }
                        scanError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.red)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            if (tabIndex == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = nlpText,
                        onValueChange = { nlpText = it },
                        label = { Text("Describe your expense") },
                        placeholder = { Text("spent ${baseCurrency.symbol}45 on lunch yesterday #work") },
                        modifier = Modifier.weight(1f).testTag("quick_add_nlp_input"),
                        singleLine = true,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CasheroTheme.colors.accent.copy(alpha = 0.14f),
                        modifier = Modifier.size(52.dp).testTag("quick_add_voice_btn"),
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
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.red)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val parsed = IntelligenceEngine.parseQuickAddNlp(nlpText, baseCurrency.code)
                        if (parsed.amountMinor != null) {
                            entryCurrencyCode = baseCurrency.code
                            amount = MoneyUtils.minorToPlainInput(parsed.amountMinor, baseCurrency.code)
                        }
                        category = parsed.category
                        note = parsed.note
                        date = parsed.date
                        tags = parsed.tags.joinToString(", ")
                    },
                    enabled = nlpText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_parse_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Parse Entry")
                }
                Spacer(Modifier.height(12.dp))
            }

            // Amount + Live Currency selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (${entryCurrency.code})") },
                    prefix = { Text("${entryCurrency.symbol} ") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("quick_add_amount_input"),
                )
                ExposedDropdownMenuBox(
                    expanded = entryCurrMenuOpen,
                    onExpandedChange = { entryCurrMenuOpen = !entryCurrMenuOpen },
                    modifier = Modifier.width(106.dp),
                ) {
                    OutlinedTextField(
                        value = entryCurrency.code,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("FX") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(entryCurrMenuOpen) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(entryCurrMenuOpen, { entryCurrMenuOpen = false }) {
                        SupportedCurrency.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text("${opt.flag} ${opt.code}") },
                                onClick = {
                                    entryCurrencyCode = opt.code
                                    entryCurrMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            if (entryCurrencyCode != baseCurrency.code) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        fxLoading -> "Fetching live ${entryCurrencyCode}→${baseCurrency.code} rate…"
                        convertedMinor != null -> "Live FX: ≈ ${MoneyUtils.formatMinor(convertedMinor, baseCurrency.code)} (rate ${"%.4f".format(liveRate)})"
                        else -> "Live FX enabled (${entryCurrencyCode}→${baseCurrency.code})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = CasheroTheme.colors.accent,
                )
            }

            // Split Expense toggle
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Group, contentDescription = null, tint = CasheroTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Split bill with others", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = splitEnabled, onCheckedChange = { splitEnabled = it })
            }
            if (splitEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(2, 3, 4, 5, 6).forEach { n ->
                        FilterChip(
                            selected = splitCount == n,
                            onClick = { splitCount = n },
                            label = { Text("$n ways") }
                        )
                    }
                }
                if (finalShareMinor != null) {
                    val owedMinor = ((convertedMinor ?: 0L) - finalShareMinor).coerceAtLeast(0L)
                    Text(
                        "Your share: ${MoneyUtils.formatMinor(finalShareMinor, baseCurrency.code)} · Others owe: ${MoneyUtils.formatMinor(owedMinor, baseCurrency.code)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CasheroTheme.colors.teal,
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = splitParticipants,
                    onValueChange = { splitParticipants = it },
                    label = { Text("Who owes you? (optional)") },
                    placeholder = { Text("e.g. Alex, Sam") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text("WALLET", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WalletType.entries.forEach { w ->
                    FilterChip(
                        selected = wallet == w.label,
                        onClick = { wallet = w.label },
                        label = { Text(w.label) },
                        leadingIcon = {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("CATEGORY", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat.label,
                        onClick = { category = cat.label },
                        label = { Text(cat.label.substringBefore(" &"), maxLines = 1) },
                        leadingIcon = {
                            Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("What was this for?") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("quick_add_note_input"),
            )

            if (learnedSuggestion != null && learnedSuggestion.category != category) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CasheroTheme.colors.accent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, CasheroTheme.colors.accent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Based on ${learnedSuggestion.count} similar: ${learnedSuggestion.category}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { category = learnedSuggestion.category }) { Text("Use") }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags") },
                    placeholder = { Text("work, tax") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (tabIndex == 1) {
                Spacer(Modifier.height(10.dp))
                Text("RECURRING", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "One-time", "monthly" to "Monthly", "weekly" to "Weekly", "yearly" to "Yearly").forEach { (value, label) ->
                        FilterChip(selected = recurring == value, onClick = { recurring = value }, label = { Text(label) })
                    }
                }

                if (projects.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    val activeProjects = projects.filter { !it.archived }
                    val selectedProjName = activeProjects.firstOrNull { it.id == selectedProjectId }?.name ?: "No project"
                    ExposedDropdownMenuBox(
                        expanded = projectMenuOpen,
                        onExpandedChange = { projectMenuOpen = !projectMenuOpen }
                    ) {
                        OutlinedTextField(
                            value = selectedProjName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Link to project (optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = projectMenuOpen) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = projectMenuOpen, onDismissRequest = { projectMenuOpen = false }) {
                            DropdownMenuItem(text = { Text("No project") }, onClick = { selectedProjectId = null; projectMenuOpen = false })
                            activeProjects.forEach { proj ->
                                DropdownMenuItem(text = { Text(proj.name) }, onClick = { selectedProjectId = proj.id; projectMenuOpen = false })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    val saveMinor = finalShareMinor
                    val submitAmount = if (saveMinor != null && (entryCurrencyCode != baseCurrency.code || splitEnabled)) {
                        MoneyUtils.minorToPlainInput(saveMinor, baseCurrency.code)
                    } else amount
                    val submitNote = buildString {
                        append(note.trim())
                        if (entryCurrencyCode != baseCurrency.code) {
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
                    val owedMinor = if (splitEnabled && splitCount > 1 && convertedMinor != null && saveMinor != null) {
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
                },
                enabled = amount.isNotBlank() && !scanning,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("quick_add_submit_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    if (splitEnabled && finalShareMinor != null) "Add My Share (${MoneyUtils.formatMinor(finalShareMinor, baseCurrency.code)})"
                    else "Add Expense",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
