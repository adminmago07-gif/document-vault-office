package com.example.documentvault.data.ocr
object Verhoeff{
 private val d=arrayOf(
  intArrayOf(0,1,2,3,4,5,6,7,8,9),intArrayOf(1,2,3,4,0,6,7,8,9,5),intArrayOf(2,3,4,0,1,7,8,9,5,6),intArrayOf(3,4,0,1,2,8,9,5,6,7),intArrayOf(4,0,1,2,3,9,5,6,7,8),intArrayOf(5,9,6,7,8,0,4,3,2,1),intArrayOf(6,5,7,8,9,1,0,4,3,2),intArrayOf(7,6,8,9,5,2,1,0,4,3),intArrayOf(8,7,9,5,6,3,2,1,0,4),intArrayOf(9,8,5,6,7,4,3,2,1,0))
 private val p=arrayOf(
  intArrayOf(0,1,2,3,4,5,6,7,8,9),intArrayOf(1,5,7,6,2,8,3,0,9,4),intArrayOf(5,8,0,3,7,9,6,1,4,2),intArrayOf(8,9,1,6,0,4,3,5,2,7),intArrayOf(9,4,5,3,1,2,6,8,7,0),intArrayOf(4,2,8,6,5,7,3,9,0,1),intArrayOf(2,7,9,0,8,1,4,3,5,6),intArrayOf(7,0,4,3,9,5,1,2,6,8))
 fun isValid(n:String):Boolean{if(n.length!=12||!n.all(Char::isDigit))return false;var c=0;n.reversed().forEachIndexed{i,ch->c=d[c][p[i%8][ch.digitToInt()]]};return c==0}
}
