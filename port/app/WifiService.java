package dev.ctrnf.testapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/** While a Wi-Fi room is open Android is told so, with a notification: else it would stop the app, and the room with it, soon
 *  after another app comes to the front. It does nothing itself (WifiSession). */
public final class WifiService extends Service {
    private static final String CHANNEL = "wifi-room", LEAVE = "leave";
    static void start(Context c) { c.startForegroundService(new Intent(c, WifiService.class)); }
    static void stop(Context c) { c.stopService(new Intent(c, WifiService.class)); }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        L.init(this);
        NotificationManager m = getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, L.t("غرفة الواي فاي", "Wi-Fi room"), NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth) // a system picture: the app's icon stays as it is
            .setContentTitle(L.t("غرفة الواي فاي مفتوحة", "The Wi-Fi room is open"))
            .setContentText(L.t("إن تركت اللعبة أكثر من 3 دقائق تُغلق.", "Away from the game for more than 3 minutes, it is closed."))
            .setContentIntent(PendingIntent.getActivity(this, 0, getPackageManager().getLaunchIntentForPackage(getPackageName()), PendingIntent.FLAG_IMMUTABLE)) // the app as it was left
            .addAction(new Notification.Action.Builder(null, L.t("مغادرة الغرفة", "Leave the room"),
                PendingIntent.getService(this, 1, new Intent(this, WifiService.class).setAction(LEAVE), PendingIntent.FLAG_IMMUTABLE)).build())
            .setOngoing(true).build();
        startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        if (WifiSession.current == null || i != null && LEAVE.equals(i.getAction())) { WifiSession.leave(); stopSelf(); }
        return START_NOT_STICKY;
    }
    /** The app was swiped away: the room is over. */
    @Override public void onTaskRemoved(Intent i) { WifiSession.leave(); stopSelf(); }
}
