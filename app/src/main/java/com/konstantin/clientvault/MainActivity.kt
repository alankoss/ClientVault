package com.konstantin.clientvault

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.konstantin.clientvault.data.VaultRepository
import com.konstantin.clientvault.model.CompanyRecord
import com.konstantin.clientvault.ui.AppStrings
import com.konstantin.clientvault.ui.ClientVaultTheme
import com.konstantin.clientvault.ui.EnStrings
import com.konstantin.clientvault.ui.RuStrings
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : FragmentActivity() {

    private lateinit var repository: VaultRepository
    private var isUnlocked by mutableStateOf(false)
    private var suppressAutoLock by mutableStateOf(false)
    private var lastBackgroundAt: Long = 0L
    private val clipboardClearHandler = Handler(Looper.getMainLooper())

    companion object {
        // Автоблокировка при сворачивании дольше чем на 30 секунд (чтобы удобно переключаться в FortiClient)
        private const val AUTO_LOCK_GRACE_MS = 30_000L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Защита от скриншотов и скрытие превью в списке запущенных приложений Android
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repository = VaultRepository(this)

        setContent {
            ClientVaultTheme {
                var lang by remember { mutableStateOf(repository.getLanguage()) }
                val strings = if (lang == "EN") EnStrings else RuStrings

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (!isUnlocked) {
                        LockScreen(
                            strings = strings,
                            isDeviceSecure = isDeviceLockConfigured(),
                            onToggleLang = {
                                lang = if (lang == "RU") "EN" else "RU"
                                repository.setLanguage(lang)
                            },
                            onUnlockClick = { promptBiometricAuth(strings) },
                            onOpenSecuritySettings = {
                                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                            }
                        )
                    } else {
                        VaultMainScreen(
                            repository = repository,
                            strings = strings,
                            onToggleLang = {
                                lang = if (lang == "RU") "EN" else "RU"
                                repository.setLanguage(lang)
                            },
                            onLockNow = { isUnlocked = false },
                            onSetSuppressAutoLock = { suppressAutoLock = it },
                            onCopyText = { label, text, sensitive, customToast ->
                                copyToClipboardSecure(label, text, sensitive, customToast ?: strings.copiedToast)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !suppressAutoLock) {
            lastBackgroundAt = System.currentTimeMillis()
        }
    }

    override fun onStart() {
        super.onStart()
        if (suppressAutoLock) {
            suppressAutoLock = false
            lastBackgroundAt = 0L
            return
        }
        if (isUnlocked && lastBackgroundAt > 0L) {
            val elapsed = System.currentTimeMillis() - lastBackgroundAt
            if (elapsed > AUTO_LOCK_GRACE_MS) {
                isUnlocked = false
            }
            lastBackgroundAt = 0L
        }
    }

    private fun isDeviceLockConfigured(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return km.isDeviceSecure
    }

    private fun promptBiometricAuth(strings: AppStrings) {
        if (!isDeviceLockConfigured()) return

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    isUnlocked = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )

        val promptInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(strings.biometricTitle)
                .setSubtitle(strings.biometricSubtitle)
                .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
        } else {
            @Suppress("DEPRECATION")
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(strings.biometricTitle)
                .setSubtitle(strings.biometricSubtitle)
                .setDeviceCredentialAllowed(true)
                .build()
        }

        biometricPrompt.authenticate(promptInfo)
    }

    private fun copyToClipboardSecure(
        label: String,
        value: String,
        isSensitive: Boolean,
        toastMessage: String
    ) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, value)
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)

        Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()

        if (isSensitive) {
            clipboardClearHandler.removeCallbacksAndMessages(null)
            clipboardClearHandler.postDelayed({
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                } catch (_: Exception) {
                }
            }, 45_000L)
        }
    }
}

@Composable
private fun LockScreen(
    strings: AppStrings,
    isDeviceSecure: Boolean,
    onToggleLang: () -> Unit,
    onUnlockClick: () -> Unit,
    onOpenSecuritySettings: () -> Unit
) {
    LaunchedEffect(isDeviceSecure) {
        if (isDeviceSecure) {
            onUnlockClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp)
    ) {
        TextButton(
            onClick = onToggleLang,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Text(text = if (strings.langCode == "RU") "RU | EN" else "EN | RU")
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.lockSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            if (isDeviceSecure) {
                Button(
                    onClick = onUnlockClick,
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(strings.unlockButton)
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = strings.noSecurityWarning,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onOpenSecuritySettings) {
                            Text(strings.openSecuritySettings)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultMainScreen(
    repository: VaultRepository,
    strings: AppStrings,
    onToggleLang: () -> Unit,
    onLockNow: () -> Unit,
    onSetSuppressAutoLock: (Boolean) -> Unit,
    onCopyText: (label: String, value: String, isSensitive: Boolean, customToast: String?) -> Unit
) {
    val context = LocalContext.current
    var records by remember {
        mutableStateOf(
            try {
                repository.loadRecords()
            } catch (_: Exception) {
                emptyList()
            }
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    var selectedCompanyId by remember { mutableStateOf<String?>(null) }
    var editingRecord by remember { mutableStateOf<CompanyRecord?>(null) }
    var showEditScreen by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<CompanyRecord?>(null) }
    var showBackupScreen by remember { mutableStateOf(false) }
    var lastBackupTs by remember { mutableStateOf(repository.getLastBackupTimestamp()) }

    var pendingExportPassword by remember { mutableStateOf("") }
    var pendingImportPassword by remember { mutableStateOf("") }
    var pendingImportMerge by remember { mutableStateOf(true) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && pendingExportPassword.isNotEmpty()) {
            try {
                val encryptedJson = repository.createEncryptedBackupContent(records, pendingExportPassword)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                }
                repository.recordBackupTimestamp()
                lastBackupTs = repository.getLastBackupTimestamp()
                showBackupScreen = false
                Toast.makeText(context, strings.backupSavedSuccess, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Backup error: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                pendingExportPassword = ""
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pendingImportPassword.isNotEmpty()) {
            try {
                val rawContent = context.contentResolver.openInputStream(uri)?.use { input ->
                    String(input.readBytes(), Charsets.UTF_8)
                } ?: ""
                records = repository.restoreEncryptedBackupContent(
                    envelopeJson = rawContent,
                    backupPassword = pendingImportPassword,
                    mergeWithExisting = pendingImportMerge,
                    existingRecords = records
                )
                showBackupScreen = false
                Toast.makeText(context, strings.backupRestoredSuccess, Toast.LENGTH_LONG).show()
            } catch (_: Exception) {
                Toast.makeText(context, strings.backupErrorWrongPassword, Toast.LENGTH_LONG).show()
            } finally {
                pendingImportPassword = ""
            }
        }
    }

    // Диалог подтверждения удаления записи (доступен и из карточки компании)
    if (recordToDelete != null) {
        val target = recordToDelete!!
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text("${strings.deleteConfirmTitle} (${target.companyName})") },
            text = { Text(strings.deleteConfirmMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = records.filterNot { it.id == target.id }
                        repository.saveRecords(updated)
                        records = updated
                        if (selectedCompanyId == target.id) {
                            selectedCompanyId = null
                        }
                        recordToDelete = null
                    }
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Полноэкранная форма добавления / редактирования компании
    if (showEditScreen) {
        CompanyEditScreen(
            initial = editingRecord,
            strings = strings,
            onDismiss = { showEditScreen = false },
            onSave = { saved ->
                val updated = if (editingRecord == null) {
                    records + saved
                } else {
                    records.map { if (it.id == saved.id) saved else it }
                }.sortedBy { it.companyName.lowercase() }
                repository.saveRecords(updated)
                records = updated
                showEditScreen = false
            }
        )
        return
    }

    // Полноэкранный раздел зашифрованного бэкапа и восстановления
    if (showBackupScreen) {
        BackupRestoreScreen(
            strings = strings,
            lastBackupTimestamp = lastBackupTs,
            onDismiss = { showBackupScreen = false },
            onTriggerExport = { password ->
                pendingExportPassword = password
                onSetSuppressAutoLock(true)
                val dateStamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                createBackupLauncher.launch("ClientVault_Backup_$dateStamp.cvault")
            },
            onTriggerImport = { password, mergeMode ->
                pendingImportPassword = password
                pendingImportMerge = mergeMode
                onSetSuppressAutoLock(true)
                openBackupLauncher.launch(arrayOf("*/*"))
            }
        )
        return
    }

    // Полноэкранная карточка выбранной компании (открывается при нажатии на название в списке)
    val selectedCompany = remember(records, selectedCompanyId) {
        selectedCompanyId?.let { id -> records.find { it.id == id } }
    }
    if (selectedCompany != null) {
        CompanyDetailScreen(
            record = selectedCompany,
            strings = strings,
            onBack = { selectedCompanyId = null },
            onEdit = {
                editingRecord = selectedCompany
                showEditScreen = true
            },
            onDelete = { recordToDelete = selectedCompany },
            onCopy = onCopyText
        )
        return
    }

    val filteredRecords = remember(records, searchQuery) {
        records.filter { it.matchesQuery(searchQuery) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${strings.appTitle} (${records.size})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onToggleLang) {
                        Text(strings.langCode, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { showBackupScreen = true }) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = strings.backupTitle
                        )
                    }
                    IconButton(onClick = onLockNow) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Lock"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRecord = null
                    showEditScreen = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addCompany)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (records.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Business,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.emptyVaultTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.emptyVaultHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            } else if (filteredRecords.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = strings.noSearchResults,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(filteredRecords, key = { it.id }) { company ->
                        CompanyListItem(
                            companyName = company.companyName,
                            onClick = { selectedCompanyId = company.id }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompanyListItem(
    companyName: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Business,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = companyName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompanyDetailScreen(
    record: CompanyRecord,
    strings: AppStrings,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopy: (label: String, value: String, isSensitive: Boolean, customToast: String?) -> Unit
) {
    BackHandler(onBack = onBack)

    var passwordVisible by remember(record.id) { mutableStateOf(false) }
    var pskVisible by remember(record.id) { mutableStateOf(false) }

    val hasDomainInfo = record.domainNames.isNotBlank() ||
        record.domainControllers.isNotBlank() ||
        record.adminUsername.isNotBlank() ||
        record.adminPassword.isNotBlank()

    val hasVpnInfo = record.hasAnyVpnInfo()
    val hasNotes = record.notes.isNotBlank()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel
                        )
                    }
                },
                title = {
                    Text(
                        text = record.companyName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = strings.editCompany,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.delete,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!hasDomainInfo && !hasVpnInfo && !hasNotes) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = strings.emptyDetailsHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.editCompany)
                        }
                    }
                }
            }

            if (hasDomainInfo) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = strings.sectionDomain,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        if (record.domainNames.isNotBlank()) {
                            InfoRow(
                                icon = Icons.Default.Dns,
                                label = strings.fieldDomain,
                                value = record.domainNames,
                                onCopy = { onCopy(strings.fieldDomain, record.domainNames, false, null) }
                            )
                        }

                        if (record.domainControllers.isNotBlank()) {
                            InfoRow(
                                icon = Icons.Default.Dns,
                                label = strings.fieldDc,
                                value = record.domainControllers,
                                onCopy = { onCopy(strings.fieldDc, record.domainControllers, false, null) }
                            )
                        }

                        if (record.adminUsername.isNotBlank()) {
                            InfoRow(
                                icon = Icons.Default.VpnKey,
                                label = strings.fieldAdminUser,
                                value = record.adminUsername,
                                onCopy = { onCopy(strings.fieldAdminUser, record.adminUsername, false, null) }
                            )
                        }

                        if (record.adminPassword.isNotBlank()) {
                            SecretRow(
                                icon = Icons.Default.Lock,
                                label = strings.fieldAdminPassword,
                                secretValue = record.adminPassword,
                                isVisible = passwordVisible,
                                onToggleVisibility = { passwordVisible = !passwordVisible },
                                onCopy = {
                                    onCopy(
                                        strings.fieldAdminPassword,
                                        record.adminPassword,
                                        true,
                                        strings.passwordCopiedToast
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (hasVpnInfo) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = strings.sectionVpn,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        if (record.fortiGateway.isNotBlank()) {
                            InfoRow(
                                icon = Icons.Default.Router,
                                label = strings.fieldFortiGateway,
                                value = record.fortiGateway,
                                onCopy = { onCopy(strings.fieldFortiGateway, record.fortiGateway, false, null) }
                            )
                        }

                        if (record.sslVpn.isNotBlank()) {
                            InfoRow(
                                icon = Icons.Default.VpnLock,
                                label = strings.fieldSslVpn,
                                value = record.sslVpn,
                                onCopy = { onCopy(strings.fieldSslVpn, record.sslVpn, false, null) }
                            )
                        }

                        if (record.vpnSettings.isNotBlank()) {
                            InfoRow(
                                icon = Icons.Default.VpnLock,
                                label = strings.fieldVpnSettings,
                                value = record.vpnSettings,
                                onCopy = { onCopy(strings.fieldVpnSettings, record.vpnSettings, false, null) }
                            )
                        }

                        if (record.preSharedKey.isNotBlank()) {
                            SecretRow(
                                icon = Icons.Default.VpnKey,
                                label = strings.fieldPreSharedKey,
                                secretValue = record.preSharedKey,
                                isVisible = pskVisible,
                                onToggleVisibility = { pskVisible = !pskVisible },
                                onCopy = {
                                    onCopy(
                                        strings.fieldPreSharedKey,
                                        record.preSharedKey,
                                        true,
                                        strings.pskCopiedToast
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (hasNotes) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.fieldNotes,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onCopy(strings.fieldNotes, record.notes, false, null) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy notes",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = record.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SecretRow(
    icon: ImageVector,
    label: String,
    secretValue: String,
    isVisible: Boolean,
    onToggleVisibility: () -> Unit,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (isVisible) secretValue else "••••••••••••",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            )
        }
        IconButton(onClick = onToggleVisibility) {
            Icon(
                imageVector = if (isVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = "Toggle secret"
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy secret",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompanyEditScreen(
    initial: CompanyRecord?,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onSave: (CompanyRecord) -> Unit
) {
    BackHandler(onBack = onDismiss)

    var companyName by remember { mutableStateOf(initial?.companyName ?: "") }
    var domainNames by remember { mutableStateOf(initial?.domainNames ?: "") }
    var domainControllers by remember { mutableStateOf(initial?.domainControllers ?: "") }
    var adminUsername by remember { mutableStateOf(initial?.adminUsername ?: "Administrator") }
    var adminPassword by remember { mutableStateOf(initial?.adminPassword ?: "") }

    var fortiGateway by remember { mutableStateOf(initial?.fortiGateway ?: "") }
    var sslVpn by remember { mutableStateOf(initial?.sslVpn ?: "") }
    var vpnSettings by remember { mutableStateOf(initial?.vpnSettings ?: "") }
    var preSharedKey by remember { mutableStateOf(initial?.preSharedKey ?: "") }

    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var showPassword by remember { mutableStateOf(false) }
    var showPsk by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    fun commitSave() {
        if (companyName.isBlank()) {
            showError = true
            coroutineScope.launch { scrollState.animateScrollTo(0) }
            return
        }
        val record = CompanyRecord(
            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
            companyName = companyName.trim(),
            domainNames = domainNames.trim(),
            domainControllers = domainControllers.trim(),
            fortiGateway = fortiGateway.trim(),
            sslVpn = sslVpn.trim(),
            vpnSettings = vpnSettings.trim(),
            preSharedKey = preSharedKey,
            adminUsername = adminUsername.trim(),
            adminPassword = adminPassword,
            notes = notes.trim(),
            updatedAt = System.currentTimeMillis()
        )
        onSave(record)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.cancel
                        )
                    }
                },
                title = {
                    Text(
                        text = if (initial == null) strings.addCompany else strings.editCompany,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    Button(
                        onClick = { commitSave() },
                        modifier = Modifier.padding(end = 8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(strings.save)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = strings.sectionDomain,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = companyName,
                onValueChange = {
                    companyName = it
                    showError = false
                },
                label = { Text(strings.fieldCompany) },
                isError = showError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (showError) {
                Text(
                    text = strings.companyRequiredError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = domainNames,
                onValueChange = { domainNames = it },
                label = { Text(strings.fieldDomain) },
                placeholder = { Text("corp.local, company.co.il") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = domainControllers,
                onValueChange = { domainControllers = it },
                label = { Text(strings.fieldDc) },
                placeholder = { Text("DC01: 192.168.1.10, DC02: 192.168.1.11") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = adminUsername,
                onValueChange = { adminUsername = it },
                label = { Text(strings.fieldAdminUser) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = adminPassword,
                onValueChange = { adminPassword = it },
                label = { Text(strings.fieldAdminPassword) },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    Row {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                        IconButton(
                            onClick = {
                                adminPassword = generateStrongPassword(18)
                                showPassword = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = strings.generatePassword
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            Text(
                text = strings.sectionVpn,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = fortiGateway,
                onValueChange = { fortiGateway = it },
                label = { Text(strings.fieldFortiGateway) },
                placeholder = { Text("vpn.company.co.il / 192.168.1.254") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = sslVpn,
                onValueChange = { sslVpn = it },
                label = { Text(strings.fieldSslVpn) },
                placeholder = { Text("vpn.company.co.il:10443, Realm: /it, SAML") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = vpnSettings,
                onValueChange = { vpnSettings = it },
                label = { Text(strings.fieldVpnSettings) },
                placeholder = { Text("IPsec IKEv2, AES256-SHA256, DH 14, Split Tunnel") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = preSharedKey,
                onValueChange = { preSharedKey = it },
                label = { Text(strings.fieldPreSharedKey) },
                visualTransformation = if (showPsk) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    Row {
                        IconButton(onClick = { showPsk = !showPsk }) {
                            Icon(
                                imageVector = if (showPsk) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                        IconButton(
                            onClick = {
                                preSharedKey = generateStrongPassword(24)
                                showPsk = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = strings.generatePsk
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(strings.fieldNotes) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(strings.cancel)
                }
                Button(
                    onClick = { commitSave() },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(strings.save)
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupRestoreScreen(
    strings: AppStrings,
    lastBackupTimestamp: Long,
    onDismiss: () -> Unit,
    onTriggerExport: (password: String) -> Unit,
    onTriggerImport: (password: String, mergeMode: Boolean) -> Unit
) {
    BackHandler(onBack = onDismiss)

    var isExportTab by remember { mutableStateOf(true) }
    var pass1 by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var mergeMode by remember { mutableStateOf(true) }
    var showPass by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    val formattedDate = remember(lastBackupTimestamp, strings) {
        if (lastBackupTimestamp <= 0L) {
            strings.lastBackupNever
        } else {
            val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            strings.lastBackupPrefix + sdf.format(Date(lastBackupTimestamp))
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.cancel
                        )
                    }
                },
                title = {
                    Text(
                        text = strings.backupTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = isExportTab,
                    onClick = {
                        isExportTab = true
                        errorMsg = ""
                    },
                    label = { Text(strings.tabExport) }
                )
                FilterChip(
                    selected = !isExportTab,
                    onClick = {
                        isExportTab = false
                        errorMsg = ""
                    },
                    label = { Text(strings.tabImport) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = strings.backupPasswordHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = pass1,
                onValueChange = {
                    pass1 = it
                    errorMsg = ""
                },
                label = { Text(strings.backupPasswordLabel) },
                singleLine = true,
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPass = !showPass }) {
                        Icon(
                            imageVector = if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (isExportTab) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = pass2,
                    onValueChange = {
                        pass2 = it
                        errorMsg = ""
                    },
                    label = { Text(strings.backupPasswordConfirmLabel) },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mergeMode,
                        onClick = { mergeMode = true },
                        label = { Text(strings.importModeMerge) }
                    )
                    FilterChip(
                        selected = !mergeMode,
                        onClick = { mergeMode = false },
                        label = { Text(strings.importModeReplace) }
                    )
                }
            }

            if (errorMsg.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMsg,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (isExportTab) {
                Button(
                    onClick = {
                        if (pass1.length < 6) {
                            errorMsg = strings.backupShortPassError
                            return@Button
                        }
                        if (pass1 != pass2) {
                            errorMsg = strings.backupMismatchError
                            return@Button
                        }
                        onTriggerExport(pass1)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(strings.createBackupBtn)
                }
            } else {
                Button(
                    onClick = {
                        if (pass1.isEmpty()) {
                            errorMsg = strings.backupShortPassError
                            return@Button
                        }
                        onTriggerImport(pass1, mergeMode)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(strings.selectBackupFileBtn)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(strings.cancel)
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

private fun generateStrongPassword(length: Int = 18): String {
    val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    val lower = "abcdefghijkmnopqrstuvwxyz"
    val digits = "23456789"
    val symbols = "!@#\$%^&*()-_=+"
    val all = upper + lower + digits + symbols
    val rng = SecureRandom()

    val chars = mutableListOf(
        upper[rng.nextInt(upper.length)],
        lower[rng.nextInt(lower.length)],
        digits[rng.nextInt(digits.length)],
        symbols[rng.nextInt(symbols.length)]
    )
    repeat(length - chars.size) {
        chars.add(all[rng.nextInt(all.length)])
    }
    chars.shuffle(rng)
    return chars.joinToString("")
}
