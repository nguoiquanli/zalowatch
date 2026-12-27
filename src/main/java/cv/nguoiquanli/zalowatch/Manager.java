package cv.nguoiquanli.zalowatch;

import android.app.Application;
import android.content.*;
import android.os.*;
import android.telecom.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import de.robv.android.xposed.*;

/** All call mutations run on the main looper. Workers only consume immutable snapshots. */
final class Manager extends BroadcastReceiver {
    private static final String ROOT="com.samsung.android.companionapps.";
    private static final String TASK=ROOT+"incallui.primarycallerinfo.PrimaryCallerInfoDataTask";
    private static final String SERVICE=ROOT+"callservice.call.CallServiceInCallServiceImpl";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Signal> signals=new HashMap<>();
    private final Set<Call> calls=new HashSet<>();
    private final Context context;
    private final Constructor<?> constructor;
    private final Method nodes,dispatch;
    private volatile Snapshot current;
    private HistoryStore history;
    private final ThreadLocal<Snapshot> sending=new ThreadLocal<>();
    private static Manager instance;
    private record Signal(String owner,String name,String slot,long time,boolean debug,boolean bind,ResultReceiver receipt) {}
    private static final class Snapshot {
        final Call call;
        final String id,slot,name;
        volatile ResultReceiver receipt;
        volatile String node;
        volatile int attempts;
        long boundDate;
        long lastRequest;
        Snapshot(Call c,String key,String phase,String label) {
            call=c; id=key; slot=phase; name=label;
        }
        void report(int code) {
            ResultReceiver r=receipt;
            if(r!=null) r.send(code,null);
        }
        Intent labels(Intent base) {
            // Samsung selects a field using the WATCH state. During pickup, HFP
            // can still say RINGING while the phone already says ACTIVE (or vice versa).
            Intent result=new Intent(base);
            result.putExtra("incoming",name).putExtra("active",name).putExtra("background",name);
            return result;
        }
    }

    static void install() {
        XposedHelpers.findAndHookMethod(Application.class,"attach",Context.class,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                Application app=(Application)p.thisObject;
                if(instance!=null || !WatchLink.PACKAGE.equals(app.getPackageName())) return;
                try { instance=new Manager(app); }
                catch(Throwable e) { Entry.error("Manager install",e); }
            }
        });
    }

    private final Call.Callback changes=new Call.Callback() {
        @Override public void onStateChanged(Call call,int state) { refresh(); }
        @Override public void onDetailsChanged(Call call,Call.Details details) { refresh(); }
        @Override public void onCallDestroyed(Call call) { remove(call); }
    };

    private void remove(Call call) {
        if(!calls.remove(call)) return;
        call.unregisterCallback(changes);
        if(current!=null && current.call==call) signals.remove(current.id);
        refresh();
    }

    private Manager(Context c) throws Exception {
        context=c;
        Trace.init(c,false);
        ClassLoader cl=c.getClassLoader();
        Class<?> task=cl.loadClass(TASK);
        constructor=task.getDeclaredConstructor(Context.class);
        constructor.setAccessible(true);
        nodes=task.getDeclaredMethod("getNodes");
        nodes.setAccessible(true);
        dispatch=task.getDeclaredMethod("sendPrimaryCallerNameResMessage",String.class,Intent.class);
        dispatch.setAccessible(true);
        XposedBridge.hookMethod(dispatch,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                Snapshot s=current, pending=sending.get();
                if(pending!=null) {
                    if(pending!=s || (s.node!=null && !s.node.equals(p.args[0]))) p.setResult(null);
                    return;
                }
                if(s==null || !(p.args[1] instanceof Intent original)
                        || (s.node!=null && !s.node.equals(p.args[0]))
                        || original.getBooleanExtra("isEmergencyCall",false)
                        || original.getBooleanExtra("isSpamOrRiskCall",false)) return;
                p.args[1]=s.labels(original);
                Trace.log("Manager merged Samsung reply "+s.slot);
            }
        });
        Class<?> service=cl.loadClass(SERVICE);
        XposedHelpers.findAndHookMethod(service,"onCallRemoved",Call.class,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) { remove((Call)p.args[0]); }
        });
        XposedHelpers.findAndHookMethod(service,"onCallAdded",Call.class,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                Call call=(Call)p.args[0];
                if(calls.add(call)) call.registerCallback(changes,main);
                refresh();
            }
        });
        try {
            Class<?> listener=cl.loadClass(ROOT+"incallui.InCallUiWearableListenerService");
            XposedBridge.hookAllMethods(listener,"onMessageReceived",new XC_MethodHook(){
                protected void afterHookedMethod(MethodHookParam p) {
                    if(p.args.length!=1) return;
                    try {
                        Object event=p.args[0];
                        if(!"/w_apps_incallui/primary_caller_info".equals(XposedHelpers.callMethod(event,"getPath"))) return;
                        String source=(String)XposedHelpers.callMethod(event,"getSourceNodeId");
                        main.post(()->requested(source));
                    } catch(Throwable e) { Entry.error("Manager request",e); }
                }
            });
        } catch(Throwable e) { Entry.error("Manager listener",e); }
        for(int n=0;n<=1;n++) {
            String result=n==0?"accepted":"failed";
            XposedBridge.hookAllMethods(task,"lambda$sendPrimaryCallerNameResMessage$"+n,new XC_MethodHook(){
                protected void afterHookedMethod(MethodHookParam p) {
                    // Samsung's static callbacks carry no session ID. Never treat as a watch receipt.
                    if(current!=null) Trace.log("Samsung transport callback="+result);
                }
            });
        }
        try { history=History.watch(c); }
        catch(Throwable e) { Entry.error("Recents Manager install",e); }
        c.registerReceiver(this,new IntentFilter(WatchLink.ACTION),Context.RECEIVER_EXPORTED);
        XposedBridge.log("ZaloWatch Manager ready");
    }

    private void requested(String source) {
        Snapshot s=current;
        if(s==null || source==null || source.isBlank()) return;
        long now=SystemClock.elapsedRealtime();
        if(source.equals(s.node) && now-s.lastRequest<120) return;
        s.lastRequest=now;
        s.node=source;
        Trace.log("Manager watch request "+s.slot);
        s.report(3);
        send(s);
    }

    @Override public void onReceive(Context c,Intent i) {
        String pkg=getSentFromPackage();
        if(!Entry.HOST.equals(pkg)) return;
        long time=i.getLongExtra("time",-1);
        long age=SystemClock.elapsedRealtime()-time;
        String id=i.getStringExtra("id");
        if(age<0 || age>5000 || id==null) return;
        Signal old=signals.get(id);
        if(old!=null && time<old.time) return;
        boolean done=i.getBooleanExtra("done",false);
        ResultReceiver receipt=i.getParcelableExtra("receipt",ResultReceiver.class);
        boolean debug=i.getBooleanExtra("debug",false);
        Trace.set(debug);
        if(!done && receipt!=null) receipt.send(1,null);
        String name=done?null:i.getStringExtra("name");
        signals.put(id,new Signal(pkg,name,done?"":i.getStringExtra("slot"),time,debug,i.getBooleanExtra("bind",false),receipt));
        if(old==null || !Objects.equals(old.slot,i.getStringExtra("slot")))
            Trace.log("Manager source="+pkg+" hasName="+(name!=null)+" calls="+calls.size());
        refresh();
        if(old==null) main.postDelayed(()->expire(id),7500);
    }

    private void expire(String id) {
        Signal signal=signals.get(id);
        if(signal==null) return;
        long remaining=signal.time+(("active".equals(signal.slot)||"background".equals(signal.slot))?20500:7500)-SystemClock.elapsedRealtime();
        if(remaining>0) main.postDelayed(()->expire(id),remaining);
        else { signals.remove(id); refresh(); }
    }

    private void refresh() {
        Snapshot next=select();
        if(next==current) return;
        current=next;
        if(next==null) { Trace.log("Manager stopped or ambiguous"); return; }
        Trace.log("Manager confirmed via Telecom "+next.slot);
        next.report(2);
        send(next);
        // A request clears the watch cache. Cover initial listener startup only.
        for(int delay:new int[]{750,2200}) main.postDelayed(()->{
            if(current==next && next.node==null) send(next);
        },delay);
    }

    private Snapshot select() {
        if(calls.size()!=1) return null;
        Call call=calls.iterator().next();
        Call.Details d=call.getDetails();
        if(d==null || d.getCallDirection()!=Call.Details.DIRECTION_INCOMING) return null;
        PhoneAccountHandle h=d.getAccountHandle();
        if(h==null) return null;
        String pkg=h.getComponentName().getPackageName();
        if(!Entry.HOST.equals(pkg)) return null;
        String slot=switch(d.getState()) {
            case Call.STATE_RINGING -> "incoming";
            case Call.STATE_ACTIVE -> "active";
            case Call.STATE_HOLDING -> "background";
            default -> null;
        };
        if(slot==null) return null;
        Bundle extras=d.getExtras();
        String id=extras==null?null:extras.getString(WatchLink.KEY);
        String name=d.getCallerDisplayName();
        boolean untagged=id==null;
        if(untagged) {
            // Some ROMs strip Connection extras. Only correlate one live, matching sender.
            for(var entry:signals.entrySet()) {
                Signal item=entry.getValue();
                if(!pkg.equals(item.owner) || item.slot==null || item.slot.isEmpty()) continue;
                if(id!=null) return null;
                id=entry.getKey();
            }
        }
        if(id==null) return null;
        Signal signal=signals.get(id);
        if(signal!=null && (!pkg.equals(signal.owner) || signal.slot==null || signal.slot.isEmpty())) return null;
        if(untagged && signal!=null && name!=null && !name.isBlank() && !name.equals(signal.name)) return null;
        int presentation=d.getCallerDisplayNamePresentation();
        if(presentation==TelecomManager.PRESENTATION_RESTRICTED || presentation==TelecomManager.PRESENTATION_PAYPHONE) return null;
        if(signal!=null) name=signal.name;
        else if(presentation!=TelecomManager.PRESENTATION_ALLOWED) return null;
        boolean tel=d.getHandle()!=null && "tel".equalsIgnoreCase(d.getHandle().getScheme());
        name=Identity.label(name,Entry.HOST.equals(pkg),tel);
        if(name==null) return null;
        Snapshot s=current;
        if(s==null || s.call!=call || !id.equals(s.id) || !slot.equals(s.slot) || !name.equals(s.name))
            s=new Snapshot(call,id,slot,name);
        if(signal!=null) {
            Trace.set(signal.debug);
            if(s.receipt==null && signal.receipt!=null) signal.receipt.send(s.attempts>0?4:2,null);
            s.receipt=signal.receipt;
            if(tel && signal.bind && s.receipt!=null && History.account(h)
                    && d.getHandlePresentation()==TelecomManager.PRESENTATION_ALLOWED) {
                try {
                    long date=d.getCreationTimeMillis(), connected=d.getConnectTimeMillis();
                    if(connected>0 && connected<date) date=connected;
                    if(date!=s.boundDate && HistoryKey.timely(date,System.currentTimeMillis())) {
                        String alias=HistoryKey.alias(id);
                        if(alias!=null) {
                            Bundle data=new Bundle();
                            data.putLong("date",date);
                            s.receipt.send(5,data);
                            if(history!=null) history.put(date,alias);
                            s.boundDate=date;
                            Trace.log("Recents correlated incoming Zalo account");
                        }
                    }
                } catch(Throwable e) { Entry.error("Recents bind",e); }
            }
        }
        return s;
    }

    private void send(Snapshot s) {
        worker.execute(()->{
            if(current!=s) return;
            try {
                Object task=constructor.newInstance(context);
                String node=s.node;
                if(node==null) {
                    Collection<?> peers=(Collection<?>)nodes.invoke(task);
                    if(peers.size()!=1) { Trace.log("Manager peers="+peers.size()+" waiting for request"); return; }
                    node=(String)peers.iterator().next();
                }
                if(current!=s) return;
                sending.set(s);
                if(s.node!=null && !s.node.equals(node)) return;
                dispatch.invoke(task,node,s.labels(new Intent()));
                if(current==s) {
                    s.attempts++;
                    Trace.log("Manager dispatch "+s.slot+" requested="+(s.node!=null));
                    s.report(4);
                }
            } catch(Throwable e) { Entry.error("Manager send",e.getCause()==null?e:e.getCause()); }
            finally { sending.remove(); }
        });
    }
}
