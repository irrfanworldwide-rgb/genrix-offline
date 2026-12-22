package app.genrix.offline

import android.app.*
import android.content.Intent

class TransferService:Service(){
    override fun onBind(intent:Intent?)=null
    override fun onCreate(){
        super.onCreate()
        val channel="downloads"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel,"Model downloads",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        startForeground(42,Notification.Builder(this,channel).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading a Genrix model").setContentText("Open Models for progress and pause.")
            .setContentIntent(open).setOngoing(true).build())
    }
    override fun onStartCommand(intent:Intent?,flags:Int,id:Int)=START_NOT_STICKY
    override fun onTimeout(startId:Int,fgsType:Int){stopSelf()}
}
