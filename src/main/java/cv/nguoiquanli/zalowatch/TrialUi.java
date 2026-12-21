package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;

/** Started by the visible confirmation screen. Telecom owns the connection separately. */
public final class TrialUi extends Service {
    private static TrialUi instance;
    static boolean pending() { return instance!=null; }
    static boolean expecting;
    private int mode;
    private android.net.Uri localNumber;
    static boolean probe() { return instance.mode==3 || instance.mode==4; }
    private boolean audio;
    static boolean withAudio() { return instance!=null && instance.audio; }
    static android.net.Uri address() {
        return switch(instance.mode) {
            case 1 -> null;
            case 2,3 -> TestService.ADDRESS;
            case 4 -> instance.localNumber;
            default -> android.net.Uri.parse("Zalo:Call");
        };
    }
    private static android.graphics.drawable.Icon avatar() {
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(192,192,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c=new android.graphics.Canvas(b);
        android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xff1959cb);
        c.drawCircle(96,96,96,p);
        p.setColor(0xffffffff);
        p.setTextSize(78);
        p.setFakeBoldText(true);
        p.setTextAlign(android.graphics.Paint.Align.CENTER);
        c.drawText("MA",96,123,p);
        return android.graphics.drawable.Icon.createWithBitmap(b);
    }
    private final Handler timer=new Handler(Looper.getMainLooper());
    private static final int ID=17;
    private static final String CHANNEL="trial";
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(instance!=null) return START_NOT_STICKY;
        instance=this;
        mode=intent.getIntExtra("mode",0);
        audio=intent.getBooleanExtra("audio",false);
        if(mode==4) localNumber=android.net.Uri.fromParts("tel",intent.getStringExtra("digits"),null);
        Trace.log("Simulation mode="+mode+" address="+(mode==4?"tel:redacted":address())+" audio="+audio);
        try {
            channel(this);
            TestService.Trial call=TestService.current;
            if(call==null) {
                publish(builder(this).setContentTitle("Zalo Watch")
                    .setContentText("Đang kết nối Telecom…").setOnlyAlertOnce(true).build());
                if(mode==5) {
                    CallerCard.post(this,2,TestService.NAME,true);
                    timer.postDelayed(this::requestCall,4000);
                } else requestCall();
            } else show(this,call);
        } catch(RuntimeException e) {
            report("foreground setup",e);
            close(this);
        }
        return START_NOT_STICKY;
    }
    private void requestCall() {
        if(instance!=this) return;
        try {
                android.telecom.PhoneAccountHandle h=new android.telecom.PhoneAccountHandle(
                    new ComponentName(this,TestService.class),"WatchTest");
                Bundle extras=new Bundle();
                if(address()!=null) extras.putParcelable(android.telecom.TelecomManager.EXTRA_INCOMING_CALL_ADDRESS,address());
                expecting=true;
                getSystemService(android.telecom.TelecomManager.class).addNewIncomingCall(h,extras);
                timer.postDelayed(()->{
                    if(TestService.current==null) close(this);
                },10000);
        } catch(RuntimeException e) {
            report("incoming call",e);
            android.widget.Toast.makeText(this,"Không tạo được cuộc gọi thử. Hãy kiểm tra log.",1).show();
            close(this);
        }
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
        startForeground(ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL|(audio?ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE:0));
    }
    static void report(String step,Exception e) {
        Trace.log(step+" "+e.getClass().getSimpleName()+" at "+java.util.Arrays.stream(e.getStackTrace()).limit(5)
            .map(StackTraceElement::toString).collect(java.util.stream.Collectors.joining(" | ")));
    }
    static void show(Context c,TestService.Trial call) {
        boolean active=call.getState()==android.telecom.Connection.STATE_ACTIVE;
        if(active) CallerCard.cancel(c,2);
        String caption=active?(call.record?"Đang thử micro · Tối đa 30 giây":"Thử tên · Không ghi âm")
            :(TestService.ADDRESS.equals(call.identity)?TestService.NUMBER:"Cuộc gọi thử");
        String title=call.probe?"ZW Notice":TestService.NAME;
        if(instance!=null) {
            try {
                Person.Builder caller=new Person.Builder().setName(title).setIcon(avatar());
                if(call.identity!=null) caller.setUri(call.identity.toString());
                Person person=caller.build();
                Notification.CallStyle style=active
                    ?Notification.CallStyle.forOngoingCall(person,call.action("end"))
                    :Notification.CallStyle.forIncomingCall(person,call.action("reject"),call.action("answer"));
                instance.publish(builder(c).setStyle(style).setLargeIcon(avatar())
                    .setSubText(caption).build());
                Trace.log("Foreground CallStyle posted active="+active);
                return;
            } catch(RuntimeException e) { report("CallStyle",e); }
        }
        try {
            channel(c);
            Notification.Builder b=builder(c).setContentTitle(title)
                .setContentText(caption);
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
        expecting=false;
        CallerCard.cancel(c,2);
        if(instance!=null) {
            instance.stopForeground(STOP_FOREGROUND_REMOVE);
            instance.stopSelf();
            instance=null;
        }
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
    @Override public void onDestroy() {
        timer.removeCallbacksAndMessages(null);
        if(instance==this) { instance=null; expecting=false; }
        super.onDestroy();
    }
}
