package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.bluetooth.BluetoothDevice;
import android.net.Uri;
import android.os.*;
import android.telecom.*;
import java.lang.reflect.*;
import java.util.*;
import de.robv.android.xposed.*;

/** Recents integration is confined to the four scoped phone packages. */
final class History {
    static final String DIALER="com.samsung.android.dialer";
    static final String BLUETOOTH="com.android.bluetooth";
    static String source(String pkg) {
        if(DIALER.equals(pkg)) return "phone";
        if(WatchLink.PACKAGE.equals(pkg)) return "watch";
        if(BLUETOOTH.equals(pkg)) return "bluetooth";
        return null;
    }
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
                p.args[0]=a.toBuilder().addSupportedUriScheme(PhoneAccount.SCHEME_SIP).setExtras(extras).build();
                Trace.log("Recents requested self-managed logging");
            }
        });
    }

    static void installDialer() {
        XposedHelpers.findAndHookMethod(Application.class,"attach",Context.class,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                Application app=(Application)p.thisObject;
                if(!DIALER.equals(app.getPackageName())) return;
                try { guardDirect(app.getClassLoader()); }
                catch(Throwable e) { Entry.error("Recents direct guard unavailable",e); }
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
        Field action=field(data,"K",base), number=field(base,"h",String.class);
        Method selected=data.getDeclaredMethod("q");
        if(selected.getReturnType()!=String.class) return;
        selected.setAccessible(true);
        Field id=field(base,"E",long.class), component=field(base,"C",String.class);
        Field type=field(base,"m",int.class);
        Method bind=cl.loadClass("t6.f").getDeclaredMethod("b",cl.loadClass("Pb.g"),cl.loadClass("q6.e"));
        Method place=cl.loadClass("R6.h").getDeclaredMethod("h",int.class,data);
        if(bind.getReturnType()!=data || place.getReturnType()!=void.class) return;
        XposedBridge.hookMethod(place,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                int tag=(int)p.args[0];
                if(!HistoryKey.voiceAction(tag) || p.args[1]==null) return;
                Object row=action.get(p.args[1]);
                if(row==null) return;
                String raw=(String)number.get(row), service=(String)component.get(row);
                // Stop an identified Zalo row before invoking any further Samsung code.
                if(!HistoryKey.owner(service) && !HistoryKey.marked(raw)) {
                    // A grouped row can have a different selected address.
                    if(!HistoryKey.marked((String)selected.invoke(p.args[1]))) return;
                }
                p.setResult(null);
                try {
                    String choice=(String)selected.invoke(p.args[1]);
                    HistoryKey.Action result=HistoryKey.selected(tag,service,raw,choice,id.getLong(row),type.getInt(row));
                    if(result==HistoryKey.Action.CALLBACK) request(app,HistoryKey.alias(raw,false));
                    else Trace.event("Recents stopped unverified or legacy row");
                } catch(Throwable e) { Entry.error("Recents selection",e); }
            }
        });
        Trace.event("Recents Samsung Dialer ready");
    }

    // A direct or detail-screen number lacks the selected history row. Never dial a
    // module reference as a number or trigger a Zalo call from an arbitrary intent.
    private static void guardDirect(ClassLoader cl) throws Exception {
        Method place=cl.loadClass("fb.d").getDeclaredMethod("i",String.class,cl.loadClass("fb.a"));
        if(place.getReturnType()!=void.class) return;
        XposedBridge.hookMethod(place,new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!HistoryKey.marked((String)p.args[0])) return;
                p.setResult(null);
                Trace.event("Recents stopped direct dialing of reference");
            }
        });
    }

    static void installBluetooth(ClassLoader cl) {
        try {
            // Only the HFP dial request. No Bluetooth traffic, contact or call-log listener.
            Class<?> service=cl.loadClass("com.android.bluetooth.hfp.HeadsetService");
            Method method=service.getDeclaredMethod("dialOutgoingCall",BluetoothDevice.class,String.class);
            if(method.getReturnType()!=boolean.class || !Context.class.isAssignableFrom(service))
                throw new NoSuchMethodException("dialOutgoingCall");
            XposedBridge.hookMethod(method,new XC_MethodHook(){
                protected void beforeHookedMethod(MethodHookParam p) {
                    String address=(String)p.args[1];
                    if(!HistoryKey.marked(address)) return;
                    // Suppress the PSTN attempt and let the stack finish its HFP request.
                    p.setResult(false);
                    String key=HistoryKey.alias(address,true);
                    if(key!=null && p.args[0]!=null) request((Context)p.thisObject,key);
                    else Trace.event("Recents stopped unsupported HFP reference");
                }
            });
            Trace.event("Recents Bluetooth HFP ready");
        } catch(Throwable e) { Entry.error("Recents unsupported HFP",e); }
    }

    static void watch(Context app) throws Exception {
        // Keep redial independent of the presence/timing of the log sync service.
        XposedHelpers.findAndHookMethod(TelecomManager.class,"placeCall",Uri.class,Bundle.class,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!(p.args[0] instanceof Uri uri)) return;
                String raw=uri.getSchemeSpecificPart();
                if(!HistoryKey.marked(raw)) return;
                p.setResult(null);
                String key=HistoryKey.alias(raw,true);
                if(key!=null) request(app,key);
                else Trace.event("Recents stopped unsupported watch reference");
            }
        });
        Class<?> sync=app.getClassLoader().loadClass("com.samsung.android.companionapps.contacts.sdk.LogsSyncManager");
        Method rows=sync.getDeclaredMethod("getCallLogList",String.class,String.class,String.class);
        if(!List.class.isAssignableFrom(rows.getReturnType())) throw new IllegalArgumentException("sync");
        XposedBridge.hookMethod(rows,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                if(!(p.getResult() instanceof List<?> list)) return;
                try {
                    int refs=0, labels=0;
                    for(Object row:list) {
                        if(row==null) continue;
                        String raw=read(row,"getNumber");
                        String key=HistoryKey.alias(raw,false);
                        if(key==null) continue;
                        refs++;
                        if(!"1".equals(read(row,"getPresentation"))) continue;
                        // Keep the opaque address, and the original caller label if Samsung
                        // recorded CNAP but could not match a local telephone contact.
                        String name=read(row,"getCnapName");
                        if(name==null || name.isBlank()) name=read(row,"getCachedName");
                        if(name!=null && !name.isBlank() && !HistoryKey.marked(name)) {
                            XposedHelpers.callMethod(row,"setCachedName",Identity.label(name,true,false));
                            labels++;
                        }
                    }
                    if(refs>0) Trace.log("Recents watch sync references="+refs+" labels="+labels);
                } catch(Throwable e) { Entry.error("Recents watch copy",e); }
            }
        });
    }

    private static String read(Object row,String getter) {
        return (String)XposedHelpers.callMethod(row,getter);
    }

    private static void request(Context c,String alias) {
        if(alias==null || !alias.equals(HistoryKey.alias(alias,false))) return;
        Context app=c.getApplicationContext();
        if(app==null || source(app.getPackageName())==null) return;
        main.post(()->{
            long now=SystemClock.elapsedRealtime();
            if(lastAction!=0 && now-lastAction<1800) {
                Trace.event("Recents refused repeated action");
                return;
            }
            lastAction=now;
            new Action(app,alias,now).send();
        });
    }

    private static final class Action extends ResultReceiver {
        private final Context app;
        private final Intent intent;
        private final long sent;
        private int count;
        private boolean done;
        Action(Context c,String alias,long time) {
            super(main);
            app=c; sent=time;
            intent=new Intent(Redial.ACTION).setPackage(Entry.HOST)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY|Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra("reply",this).putExtra("sent",sent)
                    .putExtra("alias",alias).putExtra("nonce",UUID.randomUUID().toString());
        }
        private void send() {
            if(done) return;
            if(SystemClock.elapsedRealtime()-sent>5000 || count>=6) {
                done=true;
                Trace.event("Recents Zalo timeout");
                return;
            }
            if(count==0) Trace.event("Recents request source="+source(app.getPackageName()));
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
