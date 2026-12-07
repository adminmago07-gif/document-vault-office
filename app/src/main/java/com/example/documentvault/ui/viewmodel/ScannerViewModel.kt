package com.example.documentvault.ui.viewmodel
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.documentvault.data.scanner.ScanQuality
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
@HiltViewModel class ScannerViewModel @Inject constructor(app:Application):AndroidViewModel(app){
 var lastQuality:ScanQuality.Result?=null;private set
 fun assess(bytes:ByteArray):ScanQuality.Result?{val b=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:return null;return ScanQuality.assess(b).also{lastQuality=it;b.recycle()}}
}
