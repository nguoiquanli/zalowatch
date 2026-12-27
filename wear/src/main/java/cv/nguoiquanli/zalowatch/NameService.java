package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.os.*;
import com.google.android.gms.wearable.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import com.google.android.gms.tasks.Tasks;

public final class NameService extends WearableListenerService {
    static final String CHANNEL="caller_v1";
    static final int ID=35;
    static NotificationManager channel(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=new NotificationChannel(CHANNEL,"Tên người gọi",NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null,null);
        ch.enableVibration(false);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        return nm;
    }

    @Override public void onMessageReceived(MessageEvent event) {
        if(!Delivery.PATH.equals(event.getPath())) return;
        try {
            Delivery d=Delivery.decode(event.getData());
            int result=apply(d);
            byte[] ack=(d.token()+"/"+result).getBytes(StandardCharsets.UTF_8);
            Tasks.await(Wearable.getMessageClient(this).sendMessage(event.getSourceNodeId(),Delivery.ACK,ack),
                    2,TimeUnit.SECONDS);
        } catch(Exception ignored) { /* Heartbeats retry. Never log the payload. */ }
    }

    private synchronized int apply(Delivery d) throws InterruptedException {
        SharedPreferences prefs=getSharedPreferences("delivery",0);
        if(!d.fresh(System.currentTimeMillis()) ||
                !d.newerThan(prefs.getLong("time",0),prefs.getLong("seq",0))) return Delivery.STALE;
        NotificationManager nm=channel(this);
        String previous=prefs.getString("id","");
        if(d.name.isEmpty() && !d.id.equals(previous) && !previous.isEmpty()) return Delivery.STALE;
        prefs.edit().putLong("time",d.issued).putLong("seq",d.sequence)
                .putString("id",d.name.isEmpty()?"":d.id).apply();
        if(d.name.isEmpty()) { nm.cancel(ID); return Delivery.CLEARED; }
        if(!nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL).getImportance()==0)
            return Delivery.BLOCKED;
        if(!previous.equals(d.id)) nm.cancel(ID);
        Notification n=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(d.name)
            .setContentText(d.demo?"Zalo Watch · Gọi thử":"Zalo · Cuộc gọi đến")
            .setOnlyAlertOnce(true).setLocalOnly(true).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setTimeoutAfter(Delivery.TTL)
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,WatchActivity.class),
                    PendingIntent.FLAG_IMMUTABLE)).build();
        nm.notify(ID,n);
        for(int i=0;i<4;i++) {
            for(var item:nm.getActiveNotifications())
                if(item.getId()==ID && d.name.equals(item.getNotification().extras.getString(Notification.EXTRA_TITLE)))
                    return Delivery.POSTED;
            Thread.sleep(50);
        }
        return Delivery.RECEIVED;
    }
}
