package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.Context;
import android.telecom.*;
import android.text.TextUtils;
import android.os.*;
import java.util.WeakHashMap;

/** Ordinary notification, separately bridgeable from the native Telecom UI. */
final class CallerCard {
    private static final String CHANNEL="cv.nguoiquanli.zalowatch.caller";
    private static final WeakHashMap<Connection,Integer> ids=new WeakHashMap<>();
    private static Context host;

    static boolean post(Context context,int id,String label,boolean demo) {
        try {
            NotificationManager manager=context.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Zalo Watch · Tên người gọi",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(null,null);
            channel.enableVibration(true);
            channel.setShowBadge(false);
            manager.createNotificationChannel(channel);
            int importance=manager.getNotificationChannel(CHANNEL).getImportance();
            Trace.log("Caller card enabled="+manager.areNotificationsEnabled()+" importance="+importance);
            if(!manager.areNotificationsEnabled() || importance==NotificationManager.IMPORTANCE_NONE) return false;
            Notification card=new Notification.Builder(context,CHANNEL)
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle(label)
                .setContentText(demo?"Zalo Watch · Thử hiển thị tên":"Zalo · Cuộc gọi đến")
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setLocalOnly(false).setTimeoutAfter(demo?15000:45000).setOnlyAlertOnce(true).build();
            manager.notify(CHANNEL,id,card);
            Trace.log("Caller card posted locally demo="+demo);
            return true;
        } catch(RuntimeException e) {
            Trace.log("Caller card failed "+e.getClass().getSimpleName());
            return false;
        }
    }
    static void cancel(Context c,int id) {
        try { c.getSystemService(NotificationManager.class).cancel(CHANNEL,id); }
        catch(RuntimeException ignored) {}
    }
    static void observe(Context c,Connection connection) {
        Context app=c.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(()->watch(app,connection,0));
    }
    private static void watch(Context c,Connection conn,int attempt) {
        host=c;
        if(!Entry.prefs.getBoolean("callerCard",false)) { clear(); return; }
        if(conn.getState()!=Connection.STATE_RINGING || attempt>=90) {
            Integer old=ids.remove(conn);
            if(old!=null) cancel(c,old);
            return;
        }
        String name=conn.getCallerDisplayName();
        boolean allowed=conn.getCallerDisplayNamePresentation()==TelecomManager.PRESENTATION_ALLOWED
                && !TextUtils.isEmpty(name);
        if(!allowed) {
            Integer old=ids.remove(conn);
            if(old!=null) cancel(c,old);
        } else if(!ids.containsKey(conn)) {
            int id=System.identityHashCode(conn);
            if(!post(c,id,name,false)) return;
            ids.put(conn,id);
        }
        new Handler(Looper.getMainLooper()).postDelayed(()->watch(c,conn,attempt+1),500);
    }
    static void clear() {
        if(host!=null) for(int id:ids.values()) cancel(host,id);
        ids.clear();
    }
}
