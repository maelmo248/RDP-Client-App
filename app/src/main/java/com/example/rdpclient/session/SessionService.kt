package com.example.rdpclient.session

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.rdpclient.R
import com.example.rdpclient.rdp.SessionManager

/**
 * Service de premier plan : garde la session RDP ouverte quand on quitte l'appli
 * (pour aller copier un texte dans une autre appli, répondre à un message, etc.)
 * et affiche la notification « Connecté à … ».
 */
class SessionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                SessionManager.current?.disconnect()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val name = intent?.getStringExtra(EXTRA_NAME) ?: "l'ordinateur"
        val deviceId = intent?.getStringExtra(EXTRA_DEVICE_ID).orEmpty()
        createChannel()

        val openIntent = PendingIntent.getActivity(
            this, 0,
            SessionActivity.launchIntent(this, deviceId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnectIntent = PendingIntent.getService(
            this, 1,
            Intent(this, SessionService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_computer)
            .setContentTitle("Connecté à $name")
            .setContentText("La session reste ouverte. Touchez pour y revenir.")
            .setContentIntent(openIntent)
            .addAction(R.drawable.ic_power, "Déconnecter", disconnectIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        return START_NOT_STICKY
    }

    /** L'appli est fermée depuis les applis récentes : on ferme proprement la session. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        SessionManager.current?.disconnect()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "Session en cours", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Indique qu'une session Bureau à distance reste ouverte"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "session"
        private const val NOTIFICATION_ID = 42
        private const val EXTRA_NAME = "name"
        private const val EXTRA_DEVICE_ID = "device_id"
        private const val ACTION_DISCONNECT = "com.example.rdpclient.DISCONNECT"
        private const val ACTION_STOP = "com.example.rdpclient.STOP"

        fun start(context: Context, deviceId: String, name: String) {
            val intent = Intent(context, SessionService::class.java)
                .putExtra(EXTRA_DEVICE_ID, deviceId)
                .putExtra(EXTRA_NAME, name)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, SessionService::class.java)) }
        }
    }
}
