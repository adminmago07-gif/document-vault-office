package com.example.documentvault.data.security
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
class ClipboardProtector @Inject constructor(@ApplicationContext private val context: Context) { private val handler=Handler(Looper.getMainLooper())
 fun copy(label:String,value:String,clearAfter:Int){val cm=context.getSystemService(ClipboardManager::class.java);cm.setPrimaryClip(ClipData.newPlainText(label,value));if(clearAfter>0)handler.postDelayed({runCatching{cm.clearPrimaryClip()}},clearAfter*1000L)}
}
