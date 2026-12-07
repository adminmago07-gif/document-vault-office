package com.example.documentvault.data.security
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
class CryptoManager{
 private val alias="document_vault_master_key"
 private fun key():SecretKey{
  val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  (ks.getKey(alias,null) as? SecretKey)?.let{return it}
  val kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
  kg.init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
  return kg.generateKey()
 }
 fun encrypt(bytes:ByteArray):String{val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());val iv=c.iv;val ct=c.doFinal(bytes);return Base64.encodeToString(ByteBuffer.allocate(1+iv.size+ct.size).put(iv.size.toByte()).put(iv).put(ct).array(),Base64.NO_WRAP)}
 fun decrypt(encoded:String):ByteArray{val all=Base64.decode(encoded,Base64.NO_WRAP);val b=ByteBuffer.wrap(all);val n=b.get().toInt();require(n in 12..16);val iv=ByteArray(n).also(b::get);val ct=ByteArray(b.remaining()).also(b::get);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv));return c.doFinal(ct)}
}
