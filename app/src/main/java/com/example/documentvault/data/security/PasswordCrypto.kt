package com.example.documentvault.data.security
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
object PasswordCrypto{
 private const val ITER=310_000
 fun encrypt(bytes:ByteArray,password:CharArray):String{val salt=ByteArray(16).also(SecureRandom()::nextBytes);val iv=ByteArray(12).also(SecureRandom()::nextBytes);val key=derive(password,salt);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,GCMParameterSpec(128,iv));val ct=c.doFinal(bytes);password.fill('\u0000');return Base64.encodeToString(byteArrayOf(salt.size.toByte())+salt+iv+ct,Base64.NO_WRAP)}
 fun decrypt(encoded:String,password:CharArray):ByteArray{val all=Base64.decode(encoded,Base64.NO_WRAP);val saltLen=all[0].toInt();val salt=all.copyOfRange(1,1+saltLen);val iv=all.copyOfRange(1+saltLen,1+saltLen+12);val ct=all.copyOfRange(1+saltLen+12,all.size);val key=derive(password,salt);password.fill('\u0000');val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,iv));return c.doFinal(ct)}
 private fun derive(password:CharArray,salt:ByteArray):SecretKeySpec{val spec=PBEKeySpec(password,salt,ITER,256);return try{SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")}finally{spec.clearPassword()}}
}
