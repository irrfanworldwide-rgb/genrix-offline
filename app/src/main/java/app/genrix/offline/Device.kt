package app.genrix.offline

import android.app.ActivityManager
import android.app.Application
import android.os.Build

data class Device(val ram:Long,val available:Long,val free:Long,val cores:Int,val chip:String) {
    // Estimates only. Reserve RAM for Android, the KV cache and temporary buffers.
    val budget:Long get() {
        val total=if(ram>0) ram else 2_000_000_000L
        val usable=if(available>0) available else total/2
        return minOf(total*60/100,usable*80/100).coerceAtLeast(0)
    }
    fun fits(bytes:Long)=bytes in 1..budget
    fun hasSpace(bytes:Long)=bytes<=0 || free>=bytes+64_000_000L
    fun slow(bytes:Long)=bytes>budget*2/3 || (cores<=4 && bytes>500_000_000L)
    companion object {
        fun read(app:Application):Device {
            val m=ActivityManager.MemoryInfo()
            app.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
            val chip=if(Build.VERSION.SDK_INT>=31) Build.SOC_MODEL else Build.HARDWARE
            return Device(m.totalMem,m.availMem,app.noBackupFilesDir.usableSpace,
                Runtime.getRuntime().availableProcessors(),chip?.takeUnless {it.isBlank() || it=="unknown"}?:"ARM64")
        }
    }
}
