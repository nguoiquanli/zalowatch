package cv.nguoiquanli.zalowatch;

import android.app.BroadcastOptions;
import android.content.*;
import android.os.*;
import android.telecom.*;
import java.util.*;

final class WatchLink implements Runnable {
    static final String PACKAGE="com.samsung.wearable.watchuniteplugin";
    static final String ACTION="cv.nguoiquanli.zalowatch.CALL_STATE";
    static final String KEY=ACTION+".ID";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String id=UUID.randomUUID().toString();
    private final Context context;
    private final Connection call;
    private final String identity;
    private String lastSlot,lastName;
    private boolean confirmed;
    private long next;
    private final ResultReceiver receipt=new ResultReceiver(main) {
        @Override protected void onReceiveResult(int code,Bundle data) {
            if(code>=2) confirmed=true;
            if(code==5 && data!=null && identity!=null) {
                Redial.remember(data.getLong("date"),identity,id);
            }
        }
    };

    private WatchLink(Context c,Connection connection,String identity) {
        this.identity=identity;
        context=c.getApplicationContext();
        call=connection;
    }
    private boolean hasNumber() {
        android.net.Uri address=call.getAddress();
        return address!=null && "tel".equalsIgnoreCase(address.getScheme());
    }
    static void observe(Context c,Connection call,String identity) {
        if(call.getState()==Connection.STATE_DISCONNECTED) return;
        WatchLink link=new WatchLink(c,call,identity);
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
        if(changed||done||now>=next) {
            boolean active="active".equals(slot) || "background".equals(slot);
            send(new Intent(ACTION).setPackage(PACKAGE).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                    .putExtra("slot",slot).putExtra("name",name).putExtra("done",done)
                    .putExtra("bind",identity!=null).putExtra("debug",Trace.active()));
            if(changed) Trace.log("WatchLink slot="+slot+" hasName="+(name!=null)+" tel="+hasNumber());
            next=now+(confirmed && active?15000:3000);
            lastSlot=slot;
            lastName=name;
        }
        if(!done) main.postDelayed(this,confirmed && state==Connection.STATE_ACTIVE?950:300);
    }
}
