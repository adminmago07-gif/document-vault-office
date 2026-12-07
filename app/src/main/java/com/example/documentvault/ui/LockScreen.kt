package com.example.documentvault.ui
import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.documentvault.data.security.PinManager
import com.example.documentvault.ui.security.AuthManager
@Composable fun LockScreen(onUnlocked:()->Unit,activity:Activity,pin:PinManager,biometricEnabled:Boolean){var value by remember{mutableStateOf("")};var error by remember{mutableStateOf<String?>(null)};Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Text("Document Vault is locked",style=MaterialTheme.typography.headlineSmall);Text("Use device authentication or your local PIN.",Modifier.padding(vertical=12.dp));if(biometricEnabled&&AuthManager.canAuthenticate(activity))Button({AuthManager.authenticate(activity,"Unlock Document Vault"){if(it)onUnlocked()}}){Text("Unlock with device authentication")};if(pin.hasPin()){OutlinedTextField(value,{value=it.filter(Char::isDigit).take(8);error=null},label={Text("PIN")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth().padding(top=10.dp));Button({if(pin.verify(value.toCharArray()))onUnlocked()else error="Incorrect PIN"},Modifier.fillMaxWidth().padding(top=8.dp)){Text("Unlock with PIN")};error?.let{Text(it,color=MaterialTheme.colorScheme.error)}}}}
