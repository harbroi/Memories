package dev.harbroi.memories

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import dev.harbroi.memories.telegram.AuthStep
import dev.harbroi.memories.ui.LoginScreen
import dev.harbroi.memories.ui.MainScreen
import dev.harbroi.memories.ui.MemoriesViewModel

class MainActivity : FragmentActivity() {

    private val viewModel: MemoriesViewModel by viewModels()
    private var showBatteryOptDialog by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.scanLocalCameraMedia()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        requestMediaPermissions()
        requestBatteryOptimizationExemptionIfNeeded()

        setContent {
            val isDarkMode by viewModel.isDarkMode.collectAsState()
            LaunchedEffect(isDarkMode) {
                val barStyle = if (isDarkMode) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            val colorScheme = if (isDarkMode) {
                darkColorScheme(
                    primary = Color.White,
                    onPrimary = Color.Black,
                    secondary = Color.White,
                    onSecondary = Color.Black,
                    background = Color.Black,
                    surface = Color(0xFF121212)
                )
            } else {
                lightColorScheme(
                    primary = Color.Black,
                    onPrimary = Color.White,
                    secondary = Color.Black,
                    onSecondary = Color.White,
                    background = Color.White,
                    surface = Color(0xFFF7F7F7),
                    surfaceVariant = Color(0xFFEDEDED)
                )
            }
            MaterialTheme(colorScheme = colorScheme) {
                Surface {
                    val authStep by viewModel.authStep.collectAsState()
                    val authError by viewModel.authError.collectAsState()

                    if (authStep != AuthStep.Ready) {
                        LoginScreen(
                            authStep = authStep,
                            authError = authError,
                            onSendPhone = viewModel::sendPhoneNumber,
                            onSendCode = viewModel::sendCode,
                            onSendPassword = viewModel::sendPassword,
                            onSendEmail = viewModel::sendEmail,
                            onSendEmailCode = viewModel::sendEmailCode,
                            onChangeNumber = viewModel::logout
                        )
                    } else {
                        MainScreen(
                            viewModel = viewModel,
                            onRequestBiometricUnlock = ::promptBiometricUnlock
                        )
                    }
                    if (showBatteryOptDialog) {
                        AlertDialog(
                            onDismissRequest = { showBatteryOptDialog = false },
                            title = { Text("Allow Background Sync") },
                            text = {
                                Text("To keep backing up your DCIM/Camera photos and videos in the background, allow Memories to ignore battery optimizations.")
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    showBatteryOptDialog = false
                                    openBatteryOptimizationSettings()
                                }) {
                                    Text("Allow")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showBatteryOptDialog = false }) {
                                    Text("Not Now")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.service.onAppResumed()
        viewModel.checkAndRefreshIfNewLocalMedia()
    }

    private fun requestMediaPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.ACCESS_MEDIA_LOCATION
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.ACCESS_MEDIA_LOCATION
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(permissions)
    }

    private fun requestBatteryOptimizationExemptionIfNeeded() {
        val prefs = getSharedPreferences("memories_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("asked_battery_opt", false)) return
        prefs.edit { putBoolean("asked_battery_opt", true) }

        val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            showBatteryOptDialog = true
        }
    }

    @SuppressLint("BatteryLife")
    private fun openBatteryOptimizationSettings() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:$packageName".toUri()
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun promptBiometricUnlock() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        val canAuth = BiometricManager.from(this).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            viewModel.setLockedFolderUnlocked(true)
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    viewModel.setLockedFolderUnlocked(true)
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Locked Folder")
            .setSubtitle("Authenticate to view locked photos and videos")
            .setAllowedAuthenticators(authenticators)
            .build()

        prompt.authenticate(info)
    }
}
