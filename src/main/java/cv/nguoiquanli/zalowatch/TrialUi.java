package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;

/** Started by the visible confirmation screen. Telecom owns the connection separately. */
public final class TrialUi extends Service {
    private static TrialUi instance;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private static final int ID=17;
    private static final String CHANNEL="trial";
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        instance=this;
        try {
            channel(this);
            TestService.Trial call=TestService.current;
            if(call==null) {
                publish(builder(this).setContentTitle("Zalo Watch")
                    .setContentText("Đang kết nối Telecom…").setOnlyAlertOnce(true).build());
                timer.postDelayed(()->{
                    if(TestService.current==null) close(this);
                },10000);
            } else show(this,call);
        } catch(RuntimeException e) {
            report("foreground setup",e);
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    private static void channel(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Cuộc gọi thử",NotificationManager.IMPORTANCE_HIGH));
        Trace.log("Notifications enabled="+nm.areNotificationsEnabled()+" importance="+nm.getNotificationChannel(CHANNEL).getImportance());
    }
    private static Notification.Builder builder(Context c) {
        return new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.sym_action_call)
            .setCategory(Notification.CATEGORY_CALL).setOngoing(true);
    }
    private void publish(Notification n) {
        startForeground(ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL);
    }
    static void report(String step,Exception e) {
        Trace.log(step+" "+e+" at "+java.util.Arrays.stream(e.getStackTrace()).limit(5)
            .map(StackTraceElement::toString).collect(java.util.stream.Collectors.joining(" | ")));
    }
    static void show(Context c,TestService.Trial call) {
        boolean active=call.getState()==android.telecom.Connection.STATE_ACTIVE;
        if(instance!=null) {
            try {
                Person person=new Person.Builder().setName(TestService.NAME).build();
                Notification.CallStyle style=active
                    ?Notification.CallStyle.forOngoingCall(person,call.action("end"))
                    :Notification.CallStyle.forIncomingCall(person,call.action("reject"),call.action("answer"));
                instance.publish(builder(c).setStyle(style).build());
                Trace.log("Foreground CallStyle posted active="+active);
                return;
            } catch(RuntimeException e) { report("CallStyle",e); }
        }
        try {
            channel(c);
            Notification.Builder b=builder(c).setContentTitle(TestService.NAME)
                .setContentText(active?"Đã kết nối · Không có âm thanh thoại":"Cuộc gọi thử đến");
            if(active) b.addAction(0,"Kết thúc",call.action("end"));
            else b.addAction(0,"Từ chối",call.action("reject")).addAction(0,"Nghe",call.action("answer"));
            c.getSystemService(NotificationManager.class).notify(ID,b.build());
            Trace.log("Standard notification posted active="+active);
        } catch(RuntimeException e) {
            report("Standard notification",e);
            android.widget.Toast.makeText(c,"Không đăng được thông báo. Cuộc gọi thử vẫn đang chạy.",1).show();
        }
    }
    static void close(Context c) {
        if(instance!=null) {
            instance.stopForeground(STOP_FOREGROUND_REMOVE);
            instance.stopSelf();
            instance=null;
        }
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
    @Override public void onDestroy() {
        timer.removeCallbacksAndMessages(null);
        if(instance==this) instance=null;
        super.onDestroy();
    }
}
