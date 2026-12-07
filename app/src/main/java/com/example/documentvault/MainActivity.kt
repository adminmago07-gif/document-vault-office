package com.example.documentvault

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.documentvault.ui.*
import com.example.documentvault.ui.theme.DocumentVaultTheme
import com.example.documentvault.ui.viewmodel.AppViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = hiltViewModel()
            val lifecycleOwner = LocalLifecycleOwner.current
            var locked by remember { mutableStateOf(false) }
            var needsPinSetup by remember { mutableStateOf(!vm.pinManager.hasPin()) }
            // PIN ban gaya to app har baar kholne par PIN maangegi
            val lockOn = vm.settingsState.appLockEnabled || !needsPinSetup && vm.pinManager.hasPin()

            DisposableEffect(lifecycleOwner, lockOn) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP && lockOn && !isChangingConfigurations) {
                        AppSession.lock()
                        locked = true
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(lockOn) {
                if (lockOn && !AppSession.unlocked) locked = true
            }

            DocumentVaultTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (needsPinSetup) {
                        SetupPinScreen { newPin ->
                            vm.pinManager.setPin(newPin.toCharArray())
                            vm.updateSettings(vm.settingsState.copy(appLockEnabled = true))
                            AppSession.unlock()
                            locked = false
                            needsPinSetup = false
                        }
                    } else if (locked) {
                        LockScreen(
                            onUnlocked = { AppSession.unlock(); locked = false },
                            activity = this@MainActivity,
                            pin = vm.pinManager,
                            biometricEnabled = vm.settingsState.biometricEnabled
                        )
                    } else {
                        val nav = rememberNavController()
                        NavHost(navController = nav, startDestination = "home") {
                            composable("home") { HomeScreen(nav, vm) }
                            composable("scan") { DocumentScannerScreen(nav, vm) }
                            composable("verify/{id}") { backStack ->
                                backStack.arguments?.getString("id")?.let { id -> VerifyScreen(nav, vm, id) }
                            }
                            composable("forms") { FormFillScreen(nav, vm) }
                            composable("form_builder") { FormBuilderScreen(nav, vm) }
                            composable("settings") {
                                SettingsScreen(
                                    nav, vm,
                                    enableAutofill = {
                                        startActivity(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                            data = android.net.Uri.parse("package:$packageName")
                                        })
                                    },
                                    lock = { AppSession.lock(); locked = true }
                                )
                            }
                            composable("privacy") { PrivacySecurityScreen(nav) }
                            composable("sheet") { SheetScreen(nav, vm) }
                        }
                    }
                }
            }
        }
    }
}

object AppSession {
    var unlocked = false
        private set
    fun unlock() { unlocked = true }
    fun lock() { unlocked = false }
}
