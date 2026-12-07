package com.example.documentvault.data.security
import android.content.Context
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
class PinManager @Inject constructor(@ApplicationContext context: Context) {
 private val prefs=context.getSharedPreferences("pin_state",Context.MODE_PRIVATE)
 private val iterations=120_000
 fun hasPin()=prefs.contains("hash")
 fun clearPin(){prefs.edit().clear().apply()}
 fun setPin(pin:CharArray){require(pin.size in 4..8);val salt=ByteArray(16).also(SecureRandom()::nextBytes);val hash=derive(pin,salt);prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("hash",Base64.encodeToString(hash,Base64.NO_WRAP)).apply();pin.fill('\u0000')}
 fun verify(pin:CharArray):Boolean{val salt=Base64.decode(prefs.getString("salt","")?:"",Base64.NO_WRAP);val expected=Base64.decode(prefs.getString("hash","")?:"",Base64.NO_WRAP);val actual=derive(pin,salt);pin.fill('\u0000');return MessageDigest.isEqual(expected,actual)}
 private fun derive(pin:CharArray,salt:ByteArray):ByteArray{val p=PBEKeySpec(pin,salt,iterations,256);return try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(p).encoded}finally{p.clearPassword()}}
}
