package cv.nguoiquanli.zalowatch;

import android.app.BroadcastOptions;
import android.content.*;
import android.os.*;
import android.telecom.*;
import java.util.*;

final class WatchLink implements Runnable {
    static final String PACKAGE="com.samsung.wearable.watchuniteplugin";
    static final String ACTION="cv.nguoiquanli.zalowatch.CALL_STATE";
    static final String DIRECT=ACTION+".WEAR", KEY=ACTION+".ID";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String id=UUID.randomUUID().toString();
    private final Context context;
    private final SharedPreferences prefs;
    private final Connection call;
    private String lastSlot,lastName;
    private boolean direct;
    private long next;
    private final ResultReceiver receipt=new ResultReceiver(main) {
        @Override protected void onReceiveResult(int code,Bundle data) {
            if(!id.equals(prefs.getString("session",""))) return;
            if(code==3) prefs.edit().putBoolean("asked",true).apply();
            if(code<10) {
                if(code<=prefs.getInt("manager",0)) return;
                prefs.edit().putInt("manager",code).apply();
            } else {
                if(prefs.getInt("wear",0)==Delivery.POSTED || code==Delivery.CLEARED) return;
                prefs.edit().putInt("wear",code).apply();
            }
            Trace.log("Delivery receipt="+code);
        }
    };

    static SharedPreferences settings(Context c) { return c.getSharedPreferences("cv.zalowatch",0); }
    static String status(Context c) {
        SharedPreferences p=settings(c);
        if(!p.contains("session")) return "Chưa có cuộc gọi đến";
        String samsung=switch(p.getInt("manager",0)) {
            case 1 -> "đã nhận tín hiệu";
            case 2 -> "đã khớp Telecom";
            case 3 -> "đồng hồ đã hỏi tên";
            case 4 -> p.getBoolean("asked",false)?"đã gửi, đồng hồ có hỏi tên":"đã gọi hàm gửi";
            default -> "chưa có phản hồi";
        };
        String wear=switch(p.getInt("wear",0)) {
            case Delivery.POSTED -> "đã xác nhận thẻ tên";
            case Delivery.RECEIVED -> "đã nhận, chưa thấy thẻ";
            case Delivery.BLOCKED -> "thiếu quyền thông báo";
            case Delivery.OFFLINE -> "không tìm thấy ứng dụng gần đây";
            case Delivery.TIMEOUT -> "chưa nhận xác nhận";
            case Delivery.STALE -> "gói cũ hoặc lệch giờ";
            case Delivery.MULTIPLE -> "nhiều đồng hồ, bỏ qua";
            case -1 -> "chưa có phản hồi";
            default -> "tắt";
        };
        return "Lần gần nhất · Samsung "+samsung+"\nWear OS · "+wear;
    }

    private WatchLink(Context c,Connection connection) {
        context=c.getApplicationContext();
        prefs=settings(context);
        call=connection;
        prefs.edit().putString("session",id).putInt("manager",0).putBoolean("asked",false)
                .putInt("wear",prefs.getBoolean("wearEnabled",false)?-1:0).apply();
    }
    static void observe(Context c,Connection call) {
        WatchLink link=new WatchLink(c,call);
        // Correlate with Call.Details without exporting the caller to extras.
        Bundle token=new Bundle();
        token.putString(KEY,link.id);
        try { call.putExtras(token); } catch(RuntimeException e) { Trace.log("No extras"); }
        link.main.post(link);
    }

    private void send(Intent i) {
        try {
            i.putExtra("id",id).putExtra("receipt",receipt).putExtra("time",SystemClock.elapsedRealtime())
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            context.sendBroadcast(i,null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
        } catch(RuntimeException e) { Trace.log("WatchLink "+e.getClass().getSimpleName()); }
    }

    public void run() {
        int state=call.getState();
        boolean done=state==Connection.STATE_DISCONNECTED;
        String slot=switch(state) {
            case Connection.STATE_RINGING -> "incoming";
            case Connection.STATE_ACTIVE -> "active";
            case Connection.STATE_HOLDING -> "background";
            default -> "";
        };
        String name=call.getCallerDisplayNamePresentation()==TelecomManager.PRESENTATION_ALLOWED
                ? call.getCallerDisplayName():null;
        if(slot.isEmpty() || name==null || name.isBlank()) name=null;
        long now=SystemClock.elapsedRealtime();
        boolean changed=!slot.equals(lastSlot)||!Objects.equals(name,lastName);
        boolean enabled="incoming".equals(slot) && name!=null && prefs.getBoolean("wearEnabled",false);
        if(changed||done||now>=next||direct!=enabled) {
            send(new Intent(ACTION).setPackage(PACKAGE).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                    .putExtra("slot",slot).putExtra("name",name).putExtra("done",done)
                    .putExtra("debug",Trace.active()));
            if(enabled || direct) {
                send(new Intent(DIRECT).setClassName(Entry.MODULE,Entry.MODULE+".WearRelay")
                        .putExtra("issued",System.currentTimeMillis()).putExtra("name",enabled?name:null));
            }
            direct=enabled;
            if(changed) Trace.log("WatchLink slot="+slot+" hasName="+(name!=null)+" direct="+direct);
            next=now+3000;
            lastSlot=slot;
            lastName=name;
        }
        if(!done) main.postDelayed(this,300);
    }
}
