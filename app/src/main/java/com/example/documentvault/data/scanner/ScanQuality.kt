package com.example.documentvault.data.scanner
import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
object ScanQuality{data class Result(val good:Boolean,val brightness:Float,val sharpness:Float,val glare:Float,val message:String)
 fun assess(b:Bitmap):Result{val h=max(1,(160f*b.height/b.width).toInt());val s=Bitmap.createScaledBitmap(b,160,h,true);var sum=0.0;var bright=0;var edge=0.0;var n=0;for(y in 1 until s.height)for(x in 1 until s.width){val c=s.getPixel(x,y);val l=.299*Color.red(c)+.587*Color.green(c)+.114*Color.blue(c);sum+=l;if(l>248)bright++;val l1=s.getPixel(x-1,y);val l2=s.getPixel(x,y-1);edge+=abs(l-(.299*Color.red(l1)+.587*Color.green(l1)+.114*Color.blue(l1)))+abs(l-(.299*Color.red(l2)+.587*Color.green(l2)+.114*Color.blue(l2)));n+=2};val br=(sum/(s.width*s.height)).toFloat();val gl=bright.toFloat()/(s.width*s.height);val sh=(edge/max(1,n)).toFloat();s.recycle();val msg=when{br<55->"Move to a brighter area.";gl>.18->"Reduce glare by changing the angle.";sh<7->"Hold your phone steady and refocus.";else->"Image quality looks good."};return Result(br in 55f..235f&&gl<.18f&&sh>=7f,br,sh,gl,msg)}
}
