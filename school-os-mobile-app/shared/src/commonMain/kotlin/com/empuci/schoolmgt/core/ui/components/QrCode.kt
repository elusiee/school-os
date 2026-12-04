package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Minimal QR Code (byte mode, ECC level M, versions 1-6) for short strings like otpauth URIs.
 * Renders as a Compose Canvas. Not a general-purpose QR library.
 */
@Composable
fun SchoolOSQrCode(data: String, modifier: Modifier = Modifier, size: Dp = 180.dp) {
    val matrix = remember(data) { runCatching { QrEncoder.encode(data) }.getOrNull() }
    Box(modifier.background(Color.White).padding(8.dp)) {
        if (matrix == null) {
            Box(Modifier.size(size))
        } else {
            Canvas(Modifier.size(size)) {
                val n = matrix.size
                val cell = this.size.width / n
                drawRect(Color.White, size = this.size)
                for (y in 0 until n) for (x in 0 until n) if (matrix[y][x]) {
                    drawRect(Color.Black, topLeft = Offset(x * cell, y * cell), size = Size(cell, cell))
                }
            }
        }
    }
}

private object QrEncoder {
    // Galois field GF(256) for QR code
    private val exp = IntArray(512)
    private val log = IntArray(256)
    init {
        var x = 1
        for (i in 0 until 255) { exp[i] = x; log[x] = i; x = x shl 1; if (x >= 256) x = x xor 0x11D }
        for (i in 255 until 512) exp[i] = exp[i - 255]
    }
    private fun gfMul(a:Int,b:Int)= if(a==0||b==0) 0 else exp[log[a]+log[b]]

    private data class Version(val ver:Int,val size:Int,val ecPerBlock:Int,val group1Blocks:Int,val group1Data:Int,val group2Blocks:Int,val group2Data:Int)
    // versions 1-6, ECC M
    private val versions = listOf(
        Version(1,21,10,1,16,0,0),
        Version(2,25,16,1,28,0,0),
        Version(3,29,26,1,44,0,0),
        Version(4,33,18,2,32,0,0),
        Version(5,37,24,2,43,0,0),
        Version(6,41,18,2,68,0,0),
        Version(7,45,20,2,78,0,0),
        Version(8,49,24,2,97,0,0),
        Version(9,53,30,2,116,0,0),
        Version(10,57,18,2,68,2,78),
    )

    fun encode(text: String): Array<BooleanArray> {
        val data = text.encodeToByteArray()
        val v = versions.firstOrNull { cap(it) >= data.size + 3 } ?: error("Text too long for QR")
        val dataCodewords = buildDataCodewords(data, v)
        val ecBlocks = makeEcBlocks(dataCodewords, v)
        val interleaved = interleave(dataCodewords, ecBlocks, v)
        val matrix = buildMatrix(v, interleaved)
        return applyBestMask(matrix)
    }

    private fun cap(v:Version): Int = v.group1Blocks*v.group1Data + v.group2Blocks*v.group2Data - 2 // approx for byte mode overhead

    private fun buildDataCodewords(data: ByteArray, v:Version): IntArray {
        val total = v.group1Blocks*v.group1Data + v.group2Blocks*v.group2Data
        val bits = ArrayList<Boolean>(total*8)
        fun put(value:Int, len:Int){ for(i in len-1 downTo 0) bits.add(((value shr i) and 1)==1) }
        put(0b0100,4) // byte mode
        put(data.size, if (v.ver <= 9) 8 else 16)
        for (b in data) put(b.toInt() and 0xFF, 8)
        put(0, minOf(4, total*8 - bits.size))
        while (bits.size % 8 != 0) bits.add(false)
        val out = IntArray(total)
        var i=0
        while (i < total) {
            if (bits.size < (i+1)*8) { val pad = if ((i - dataCodewordsCount(data,v)) % 2 == 0) 0xEC else 0x11; put(pad,8) }
            var b=0; for(j in 0 until 8) b = (b shl 1) or if (bits[i*8+j]) 1 else 0
            out[i]=b; i++
        }
        // fix padding properly
        val res = IntArray(total)
        var bi=0
        fun bitAt(idx:Int):Boolean = if (idx < bits.size) bits[idx] else false
        // rebuild cleanly
        val bits2 = ArrayList<Boolean>(total*8)
        fun put2(value:Int,len:Int){ for(k in len-1 downTo 0) bits2.add(((value shr k) and 1)==1) }
        put2(0b0100,4); put2(data.size, if (v.ver <= 9) 8 else 16); for (b in data) put2(b.toInt() and 0xFF,8)
        val terminator = minOf(4, total*8 - bits2.size); put2(0,terminator)
        while (bits2.size % 8 != 0) bits2.add(false)
        val pads = intArrayOf(0xEC,0x11); var p=0
        while (bits2.size < total*8) { put2(pads[p%2],8); p++ }
        for (idx in 0 until total){ var bb=0; for(j in 0 until 8) bb=(bb shl 1) or if(bits2[idx*8+j]) 1 else 0; res[idx]=bb }
        return res
    }

    private fun dataCodewordsCount(data:ByteArray,v:Version):Int { // rough
        val header = 4 + if (v.ver <= 9) 8 else 16
        return (header + data.size*8 + 7)/8
    }

    private fun rsGeneratorPoly(ecLen:Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until ecLen) {
            val next = IntArray(poly.size + 1)
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j+1] = next[j+1] xor gfMul(poly[j], exp[i])
            }
            poly = next
        }
        return poly
    }

    private fun calcEc(data:IntArray, ecLen:Int): IntArray {
        val gen = rsGeneratorPoly(ecLen)
        val msg = IntArray(data.size + ecLen)
        for (i in data.indices) msg[i]=data[i]
        for (i in data.indices) {
            val coef = msg[i]
            if (coef != 0) for (j in gen.indices) msg[i+j] = msg[i+j] xor gfMul(gen[j], coef)
        }
        return msg.copyOfRange(data.size, msg.size)
    }

    private fun makeEcBlocks(data:IntArray, v:Version): List<IntArray> {
        val blocks = ArrayList<IntArray>()
        var offset=0
        repeat(v.group1Blocks){ val d=data.copyOfRange(offset, offset+v.group1Data); offset+=v.group1Data; blocks.add(calcEc(d,v.ecPerBlock)) }
        repeat(v.group2Blocks){ val d=data.copyOfRange(offset, offset+v.group2Data); offset+=v.group2Data; blocks.add(calcEc(d,v.ecPerBlock)) }
        return blocks
    }

    private fun interleave(data:IntArray, ec:List<IntArray>, v:Version): IntArray {
        val total = v.group1Blocks*v.group1Data + v.group2Blocks*v.group2Data + ec.size*v.ecPerBlock
        val out = ArrayList<Int>(total)
        val maxData = maxOf(v.group1Data, if(v.group2Blocks>0) v.group2Data else 0)
        var offset=0
        val dataBlocks = ArrayList<IntArray>()
        repeat(v.group1Blocks){ dataBlocks.add(data.copyOfRange(offset, offset+v.group1Data)); offset+=v.group1Data }
        repeat(v.group2Blocks){ dataBlocks.add(data.copyOfRange(offset, offset+v.group2Data)); offset+=v.group2Data }
        for (i in 0 until maxData) for (b in dataBlocks) if (i < b.size) out.add(b[i])
        for (i in 0 until v.ecPerBlock) for (b in ec) out.add(b[i])
        return out.toIntArray()
    }

    private class Matrix(val size:Int){
        val modules = Array(size){ arrayOfNulls<Boolean>(size) }
        val reserved = Array(size){ BooleanArray(size) }
        fun set(x:Int,y:Int,v:Boolean,reserve:Boolean=false){ if(x in 0 until size && y in 0 until size){ modules[y][x]=v; if(reserve) reserved[y][x]=true } }
        fun get(x:Int,y:Int)= modules[y][x] == true
        fun isReserved(x:Int,y:Int)= reserved[y][x]
    }

    private fun buildMatrix(v:Version, codewords:IntArray): Matrix {
        val m = Matrix(v.size)
        fun placeFinder(x:Int,y:Int){
            for(dy in -1..7) for(dx in -1..7){ val xx=x+dx; val yy=y+dy; if(xx !in 0 until m.size||yy !in 0 until m.size) continue
                val on = (dx in 0..6 && (dy==0||dy==6)) || (dy in 0..6 && (dx==0||dx==6)) || (dx in 2..4 && dy in 2..4)
                m.set(xx,yy,on,true)
            }
        }
        placeFinder(0,0); placeFinder(m.size-7,0); placeFinder(0,m.size-7)
        // timing
        for(i in 8 until m.size-8){ val on=i%2==0; if(!m.isReserved(i,6)){m.set(i,6,on,true)}; if(!m.isReserved(6,i)){m.set(6,i,on,true)} }
        // alignment (versions 2+)
        val alignPos = alignmentPositions(v.ver)
        for (ay in alignPos) for (ax in alignPos) {
            if (m.isReserved(ax,ay)) continue
            for(dy in -2..2) for(dx in -2..2) m.set(ax+dx,ay+dy, maxOf(kotlin.math.abs(dx),kotlin.math.abs(dy))!=1, true)
        }
        // dark module
        m.set(8, m.size-8, true, true)
        // reserve format areas
        for(i in 0 until 9){ if(!m.isReserved(8,i)) m.set(8,i,false,true); if(!m.isReserved(i,8)) m.set(i,8,false,true) }
        for(i in 0 until 8){ if(!m.isReserved(m.size-1-i,8)) m.set(m.size-1-i,8,false,true); if(!m.isReserved(8,m.size-1-i)) m.set(8,m.size-1-i,false,true) }
        // version info for 7+
        if (v.ver >= 7) {
            val bits = versionBits(v.ver)
            for (i in 0 until 18) { val bit=((bits shr i) and 1)==1; val row=i/3; val col=i%3 + m.size-11; m.set(col,row,bit,true); m.set(row,col,bit,true) }
        }
        // place data
        var bitIndex=0
        val totalBits = codewords.size*8
        var dirUp = true
        var x = m.size-1
        while (x > 0) {
            if (x == 6) x--
            for (i in 0 until m.size) {
                val y = if (dirUp) m.size-1-i else i
                for (dx in 0..1) {
                    val xx = x-dx
                    if (xx < 0 || m.isReserved(xx,y)) continue
                    val bit = if (bitIndex < totalBits) ((codewords[bitIndex/8] shr (7 - (bitIndex%8))) and 1)==1 else false
                    m.set(xx,y,bit,false)
                    bitIndex++
                }
            }
            dirUp = !dirUp
            x -= 2
        }
        return m
    }

    private fun alignmentPositions(ver:Int): List<Int> = when(ver){
        1 -> emptyList()
        2 -> listOf(6,18)
        3 -> listOf(6,22)
        4 -> listOf(6,26)
        5 -> listOf(6,30)
        6 -> listOf(6,34)
        7 -> listOf(6,22,38)
        8 -> listOf(6,24,42)
        9 -> listOf(6,26,46)
        10 -> listOf(6,28,50)
        else -> emptyList()
    }

    private fun versionBits(ver:Int): Int {
        var bits = ver shl 12
        val poly = 0x1F25
        var b = bits
        var polyShift = poly shl 6
        for (i in 17 downTo 12) { if (((b shr i) and 1)==1) b = b xor (poly shl (i-12)) }
        return (ver shl 12) or (b and 0xFFF)
    }

    private fun formatBits(mask:Int): Int {
        val data = (0b00 shl 3) or mask // ECC M = 00
        var bits = data shl 10
        val poly = 0x537
        var b = bits
        for (i in 14 downTo 10) { if (((b shr i) and 1)==1) b = b xor (poly shl (i-10)) }
        return ((data shl 10) or (b and 0x3FF)) xor 0x5412
    }

    private fun applyBestMask(m:Matrix): Array<BooleanArray> {
        var best: Array<BooleanArray>? = null
        var bestScore = Int.MAX_VALUE
        for (mask in 0..7) {
            val out = Array(m.size){ y -> BooleanArray(m.size){ x ->
                var v = m.get(x,y)
                if (!m.isReserved(x,y)) {
                    val flip = when(mask){0->(x+y)%2==0;1->y%2==0;2->x%3==0;3->(x+y)%3==0;4->(y/2 + x/3)%2==0;5->((x*y)%2 + (x*y)%3)==0;6->(((x*y)%2 + (x*y)%3)%2)==0;else->(((x+y)%2 + (x*y)%3)%2)==0}
                    if (flip) v = !v
                }
                v
            } }
            // apply format bits
            val fmt = formatBits(mask)
            fun setFmt(x:Int,y:Int,bit:Boolean){ out[y][x]=bit }
            val locs = listOf(
                0 to 8,1 to 8,2 to 8,3 to 8,4 to 8,5 to 8,7 to 8,8 to 8,8 to 7,8 to 5,8 to 4,8 to 3,8 to 2,8 to 1,8 to 0
            )
            for (i in 0 until 15){ val bit=((fmt shr i) and 1)==1; val (x1,y1)=locs[i]; setFmt(x1,y1,bit) }
            val locs2 = listOf(
                8 to (m.size-1),8 to (m.size-2),8 to (m.size-3),8 to (m.size-4),8 to (m.size-5),8 to (m.size-6),8 to (m.size-7),
                (m.size-8) to 8,(m.size-7) to 8,(m.size-6) to 8,(m.size-5) to 8,(m.size-4) to 8,(m.size-3) to 8,(m.size-2) to 8,(m.size-1) to 8
            )
            for (i in 0 until 15){ val bit=((fmt shr i) and 1)==1; val (x2,y2)=locs2[i]; setFmt(x2,y2,bit) }
            val score = scoreMask(out)
            if (score < bestScore) { bestScore = score; best = out }
        }
        return best!!
    }

    private fun scoreMask(m:Array<BooleanArray>): Int {
        var score=0; val n=m.size
        // rule 1 rows/cols
        for (y in 0 until n){ var run=1; for(x in 1 until n){ if(m[y][x]==m[y][x-1]){run++; if(run==5) score+=3; else if(run>5) score++} else run=1 } }
        for (x in 0 until n){ var run=1; for(y in 1 until n){ if(m[y][x]==m[y-1][x]){run++; if(run==5) score+=3; else if(run>5) score++} else run=1 } }
        // rule 4 balance
        var dark=0; for(y in 0 until n) for(x in 0 until n) if(m[y][x]) dark++
        val total=n*n; val pct = dark*100/total; val prev = (pct/5)*5; val next = prev+5
        score += minOf(kotlin.math.abs(prev-50)/5, kotlin.math.abs(next-50)/5) * 10
        return score
    }
}
