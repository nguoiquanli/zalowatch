package cv.nguoiquanli.zalowatch;

import android.app.Application;
import android.content.*;
import android.os.*;
import android.telecom.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import de.robv.android.xposed.*;

final class Manager extends BroadcastReceiver {
    private static final String ROOT="com.samsung.android.companionapps.";
    private static final String TASK=ROOT+"incallui.primarycallerinfo.PrimaryCallerInfoDataTask";
    private static final String SERVICE=ROOT+"callservice.call.CallServiceInCallServiceImpl";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,State> sessions=new HashMap<>();
    private final Set<Call> calls=new HashSet<>();
    private final Context context;
    private final Constructor<?> constructor;
    private final Method execute;
    private volatile State current;
    private volatile boolean confirmed;
    private boolean serviceHook;
    private final ThreadLocal<State> sending=new ThreadLocal<>();
    private static Manager instance;

    private static final class State {
        final String owner,slot,name;
        volatile long expires;
        State(String owner,String slot,String name,long time) {
            this.owner=owner;
            this.slot=slot;
            this.name=name;
            expires=time+7000;
        }
        boolean valid() { return SystemClock.elapsedRealtime()<expires; }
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

    private Manager(Context c) throws Exception {
        context=c;
        Trace.init(c,false);
        ClassLoader cl=c.getClassLoader();
        Class<?> task=cl.loadClass(TASK);
        constructor=task.getDeclaredConstructor(Context.class);
        constructor.setAccessible(true);
        execute=task.getDeclaredMethod("execute",Intent.class);
        execute.setAccessible(true);
        // Samsung may block looking up nodes. Validate again at the final per-node send.
        XposedHelpers.findAndHookMethod(task,"sendPrimaryCallerNameResMessage",String.class,Intent.class,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                State s=current;
                State pending=sending.get();
                if(pending!=null) {
                    if(pending!=s || !pending.valid()) p.setResult(null);
                    else Trace.log("Manager dispatch slot="+s.slot);
                } else if(confirmed && s!=null && s.valid() && p.args[1] instanceof Intent original
                        && !original.getBooleanExtra("isEmergencyCall",false)
                        && !original.getBooleanExtra("isSpamOrRiskCall",false)
                        && android.text.TextUtils.isEmpty(original.getStringExtra(s.slot))) {
                    p.args[1]=new Intent(original).putExtra(s.slot,s.name);
                    Trace.log("Manager filled empty Samsung label "+s.slot);
                }
            }
        });
        try {
            Class<?> service=cl.loadClass(SERVICE);
            for(String method:new String[]{"onCallRemoved","onCallAdded"}) {
                XposedHelpers.findAndHookMethod(service,method,Call.class,new XC_MethodHook(){
                    protected void beforeHookedMethod(MethodHookParam p) {
                        Call call=(Call)p.args[0];
                        if(method.equals("onCallAdded")) calls.add(call);
                        else {
                            calls.remove(call);
                            String owner=owner(call);
                            sessions.values().removeIf(s->s.owner.equals(owner));
                        }
                        refresh();
                    }
                });
            }
            serviceHook=true;
        } catch(Throwable e) { Entry.error("Manager service",e); }
        c.registerReceiver(this,new IntentFilter(WatchLink.ACTION),Context.RECEIVER_EXPORTED);
        XposedBridge.log("ZaloWatch Manager ready service="+serviceHook);
    }

    private static String owner(Call call) {
        Call.Details details=call.getDetails();
        PhoneAccountHandle account=details.getAccountHandle();
        if(account==null || details.getCallDirection()!=Call.Details.DIRECTION_INCOMING) return "";
        String pkg=account.getComponentName().getPackageName();
        if(Entry.MODULE.equals(pkg) && !"WatchTest".equals(account.getId())) return "";
        return pkg;
    }

    @Override public void onReceive(Context c,Intent i) {
        String pkg=getSentFromPackage();
        if(!Entry.HOST.equals(pkg) && !Entry.MODULE.equals(pkg)) return;
        long time=i.getLongExtra("time",-1);
        long age=SystemClock.elapsedRealtime()-time;
        if(age<0 || age>5000) return;
        Trace.set(i.getBooleanExtra("debug",false));
        String key=pkg+i.getStringExtra("id");
        String slot=i.getStringExtra("slot"),name=i.getStringExtra("name");
        State old=sessions.get(key);
        if(i.getBooleanExtra("done",false)) sessions.remove(key);
        else if(old!=null && old.slot.equals(slot) && Objects.equals(old.name,name)) {
            old.expires=time+7000;
        } else {
            if(!"incoming".equals(slot) && !"active".equals(slot) && !"background".equals(slot)) name=null;
            sessions.put(key,new State(pkg,slot,name,time));
            Trace.log("Manager source="+pkg+" slot="+slot+" hasName="+(name!=null)
                    +" service="+serviceHook+" calls="+calls.size());
        }
        refresh();
        main.postDelayed(this::refresh,7100);
    }

    private void refresh() {
        sessions.values().removeIf(s->!s.valid());
        State next=sessions.size()==1?sessions.values().iterator().next():null;
        if(next!=null && (next.name==null || calls.size()>1 ||
                (!calls.isEmpty() && !next.owner.equals(owner(calls.iterator().next()))))) next=null;
        confirmed=next!=null && calls.size()==1;
        if(current==next) return;
        current=next;
        if(next==null) { Trace.log("Manager stopped"); return; }
        State selected=next;
        send(selected);
        main.postDelayed(()->send(selected),850);
    }

    private void send(State s) {
        if(current!=s || !s.valid()) return;
        worker.execute(()->{
            if(current!=s || !s.valid()) return;
            sending.set(s);
            try {
                Trace.log("Manager execute "+s.slot);
                execute.invoke(constructor.newInstance(context),new Intent().putExtra(s.slot,s.name));
            } catch(Throwable e) {
                Entry.error("Manager send",e.getCause()==null?e:e.getCause());
            } finally { sending.remove(); }
        });
    }
}
