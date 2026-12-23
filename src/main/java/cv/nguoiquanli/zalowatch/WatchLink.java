package cv.nguoiquanli.zalowatch;

import android.app.BroadcastOptions;
import android.content.*;
import android.os.*;
import android.telecom.*;
import java.util.*;

final class WatchLink implements Runnable {
    static final String PACKAGE="com.samsung.wearable.watchuniteplugin";
    static final String ACTION="cv.nguoiquanli.zalowatch.CALL_STATE";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String id=UUID.randomUUID().toString();
    private final Context context;
    private final Connection call;
    private String lastSlot,lastName;
    private long next;
    private WatchLink(Context c,Connection connection) {
        context=c.getApplicationContext();
        call=connection;
    }
    static void observe(Context c,Connection call) {
        WatchLink link=new WatchLink(c,call);
        link.main.post(link);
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
        if(changed||done||now>=next) {
            try {
                Intent i=new Intent(ACTION).setPackage(PACKAGE)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY|Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra("id",id).putExtra("slot",slot).putExtra("name",name)
                    .putExtra("time",now).putExtra("done",done).putExtra("debug",Trace.active());
                context.sendBroadcast(i,null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
                if(changed) Trace.log("WatchLink slot="+slot+" hasName="+(name!=null));
            } catch(RuntimeException e) { Trace.log("WatchLink "+e.getClass().getSimpleName()); }
            next=now+3000;
            lastSlot=slot;
            lastName=name;
        }
        if(!done) main.postDelayed(this,300);
    }
}
