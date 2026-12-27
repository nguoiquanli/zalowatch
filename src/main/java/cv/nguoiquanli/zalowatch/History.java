package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.telecom.*;
import java.lang.reflect.*;
import java.util.*;
import de.robv.android.xposed.*;

/** Recents integration is scoped to Zalo, Samsung Dialer and Watch8 Manager on the phone. */
final class History {
    static final String DIALER="com.samsung.android.dialer";
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static long lastAction;

    static boolean account(PhoneAccountHandle handle) {
        return handle!=null && HistoryKey.ACCOUNT.equals(handle.getId())
                && Entry.HOST.equals(handle.getComponentName().getPackageName())
                && HistoryKey.SERVICE.equals(handle.getComponentName().getClassName());
    }

    // Let Samsung write its own row, preserving Zalo's ConnectionService and the live address.
    static void enableLogging() {
        XposedHelpers.findAndHookMethod(TelecomManager.class,"registerPhoneAccount",PhoneAccount.class,
                new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!(p.args[0] instanceof PhoneAccount a) || !account(a.getAccountHandle())
                        || (a.getCapabilities()&PhoneAccount.CAPABILITY_SELF_MANAGED)==0) return;
                Bundle extras=a.getExtras()==null?new Bundle():new Bundle(a.getExtras());
                extras.putBoolean(PhoneAccount.EXTRA_LOG_SELF_MANAGED_CALLS,true);
                p.args[0]=a.toBuilder().setExtras(extras).build();
                Trace.log("Recents requested self-managed logging");
            }
        });
    }

    static void installDialer() {
        XposedHelpers.findAndHookMethod(Application.class,"attach",Context.class,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                Application app=(Application)p.thisObject;
                if(!DIALER.equals(app.getPackageName())) return;
                try { dialer(app); } catch(Throwable e) { Entry.error("Recents unsupported Dialer",e); }
            }
        });
    }

    private static Field field(Class<?> c,String name,Class<?> expected) throws Exception {
        Field f=c.getDeclaredField(name);
        if(f.getType()!=expected || Modifier.isStatic(f.getModifiers())) throw new NoSuchFieldException(name);
        f.setAccessible(true);
        return f;
    }

    private static void dialer(Application app) throws Exception {
        // One UI 8 Dialer 15.9.66.7. t6.f#b copies the selected BaseCallLog into ListActionData.
        // Validate the complete layout before hooking. Never intercept a bare tel: intent.
        ClassLoader cl=app.getClassLoader();
        Class<?> data=cl.loadClass("S6.g"), base=cl.loadClass("S6.a");
        Field action=field(data,"K",base), date=field(data,"F",long.class);
        Field id=field(base,"E",long.class), component=field(base,"C",String.class);
        Field type=field(base,"m",int.class);
        Method bind=cl.loadClass("t6.f").getDeclaredMethod("b",cl.loadClass("Pb.g"),cl.loadClass("q6.e"));
        Method place=cl.loadClass("R6.h").getDeclaredMethod("h",int.class,data);
        if(bind.getReturnType()!=data || place.getReturnType()!=void.class) return;
        XposedBridge.hookMethod(place,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                if(!HistoryKey.voiceAction((int)p.args[0]) || p.args[1]==null) return;
                Object row=action.get(p.args[1]);
                if(row==null || !HistoryKey.owner((String)component.get(row))) return;
                // A known Zalo row must never fall through to the cellular call path.
                p.setResult(null);
                long start=date.getLong(p.args[1]);
                if(id.getLong(row)<=0 || !HistoryKey.incoming(type.getInt(row))) {
                    Trace.event("Recents unsupported Zalo row");
                    return;
                }
                request(app,start,null);
            }
        });
        Trace.event("Recents Samsung Dialer ready");
    }

    static HistoryStore watch(Context app) throws Exception {
        HistoryStore store=new HistoryStore(app);
        Class<?> sync=app.getClassLoader().loadClass("com.samsung.android.companionapps.contacts.sdk.LogsSyncManager");
        Method rows=sync.getDeclaredMethod("getCallLogList",String.class,String.class,String.class);
        if(!List.class.isAssignableFrom(rows.getReturnType())) throw new IllegalArgumentException("sync");
        // The watch can drop account metadata. A non-PSTN address on the watch copy is
        // usable only if it survives the round trip through the companion intact.
        XposedHelpers.findAndHookMethod(TelecomManager.class,"placeCall",Uri.class,Bundle.class,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!(p.args[0] instanceof Uri uri)) return;
                String alias=uri.getSchemeSpecificPart();
                if(!HistoryKey.isAlias(alias)) return;
                p.setResult(null);
                request(app,store.find(alias),alias);
            }
        });
        XposedBridge.hookMethod(rows,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                if(!(p.getResult() instanceof List<?> list)) return;
                try {
                    for(Object row:list) {
                        if(row==null || !HistoryKey.owner(read(row,"getSubscriptionComponentName"))) continue;
                        String account=read(row,"getSubscriptionId");
                        if(!HistoryKey.ACCOUNT.equals(account)) continue;
                        String date=read(row,"getDate"), type=read(row,"getType");
                        if(date==null || !date.matches("[0-9]{13}") || type==null || !type.matches("[135]")) continue;
                        String ref=store.get(Long.parseLong(date));
                        if(!HistoryKey.isAlias(ref)) continue;
                        if(!"1".equals(read(row,"getPresentation"))) continue;
                        XposedHelpers.callMethod(row,"setNumber",ref);
                        XposedHelpers.callMethod(row,"setPostDialDigits","");
                        Trace.log("Recents watch reference attached");
                    }
                } catch(Throwable e) { Entry.error("Recents watch copy",e); }
            }
        });
        return store;
    }

    private static String read(Object row,String getter) {
        return (String)XposedHelpers.callMethod(row,getter);
    }

    private static void request(Context c,long date,String alias) {
        main.post(()->{
            long now=SystemClock.elapsedRealtime();
            if(now-lastAction<1800 || !HistoryKey.timely(date,System.currentTimeMillis())) {
                Trace.event("Recents refused stale or repeated action");
                return;
            }
            lastAction=now;
            new Action(c,date,alias,now).send();
        });
    }

    private static final class Action extends ResultReceiver {
        private final Context app;
        private final Intent intent;
        private final long sent;
        private int count;
        private boolean done;
        Action(Context c,long date,String alias,long time) {
            super(main);
            app=c; sent=time;
            intent=new Intent(Redial.ACTION).setPackage(Entry.HOST)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY|Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra("reply",this).putExtra("sent",sent).putExtra("date",date)
                    .putExtra("alias",alias).putExtra("nonce",UUID.randomUUID().toString());
        }
        private void send() {
            if(done) return;
            if(SystemClock.elapsedRealtime()-sent>5000 || count>=6) {
                done=true;
                Trace.event("Recents Zalo timeout");
                return;
            }
            if(count==0) Trace.event("Recents request source="+(intent.getStringExtra("alias")==null?"phone":"watch"));
            if(count==1) {
                // A cold Zalo process has no registered receiver yet. No call data is put on the launcher.
                try {
                    app.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(Entry.HOST,"com.zing.zalo.ui.ZaloLauncherActivity")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch(RuntimeException e) { Entry.error("Recents wake",e); }
            }
            try {
                app.sendBroadcast(intent,null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
            } catch(RuntimeException e) { Entry.error("Recents send",e); return; }
            main.postDelayed(this::send,++count==1?650:850);
        }

        @Override protected void onReceiveResult(int code,Bundle data) {
            if(done || SystemClock.elapsedRealtime()-sent>5500) return;
            done=true;
            if(code!=1 || data==null) { Trace.event("Recents no matching Zalo session"); return; }
            try {
                PendingIntent target=data.getParcelable("target",PendingIntent.class);
                if(target==null || !target.isActivity() || !Entry.HOST.equals(target.getCreatorPackage())) return;
                ActivityOptions opts=ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                target.send(app,0,null,null,null,null,opts.toBundle());
                Trace.event("Recents dispatched to Zalo");
            } catch(Exception e) { Entry.error("Recents dispatch",e); }
        }
    }
}
