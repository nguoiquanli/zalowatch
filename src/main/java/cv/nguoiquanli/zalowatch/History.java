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
                try { SamsungRecents.install(app); } catch(Throwable e) { Entry.error("Recents display unavailable",e); }
                try { dialer(app); } catch(Throwable e) { Entry.error("Recents unsupported Dialer",e); }
            }
        });
    }

    static Field field(Class<?> c,String name,Class<?> expected) throws Exception {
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
        Field presentation=field(data,"k",int.class);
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
                    if(result==HistoryKey.Action.CALLBACK && presentation.getInt(p.args[1])==1) {
                        Trace.event("Recents phone list selected");
                        request(app,HistoryKey.alias(raw,false));
                    }
                    else Trace.event("Recents stopped unverified or legacy row");
                } catch(Throwable e) { Entry.error("Recents selection",e); }
            }
        });
        Trace.event("Recents Samsung Dialer ready");

        // R6.h.c builds the action strip, sometimes with just the history icon.
        // Use the native single voice button (tag 11) plus history, never SIM 1/2.
        Class<?> helper=place.getDeclaringClass();
        Method expand=helper.getDeclaredMethod("c",data,boolean.class);
        Method voice=helper.getDeclaredMethod("l",data), info=helper.getDeclaredMethod("a",data);
        if(expand.getReturnType()!=void.class || voice.getReturnType()!=void.class
                || info.getReturnType()!=void.class) return;
        voice.setAccessible(true);
        info.setAccessible(true);
        Class<?> lazy=cl.loadClass("Wh.j");
        Field icons=field(data,"L",lazy);
        Method value=lazy.getDeclaredMethod("getValue");
        value.setAccessible(true);
        XposedBridge.hookMethod(expand,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                Object item=p.args[0];
                if(p.hasThrowable() || item==null) return;
                Object row=action.get(item);
                if(row==null) return;
                String raw=(String)number.get(row);
                if(HistoryKey.alias(raw,false)==null || presentation.getInt(item)!=1) return;
                if(HistoryKey.selected(11,(String)component.get(row),raw,(String)selected.invoke(item),
                        id.getLong(row),type.getInt(row))!=HistoryKey.Action.CALLBACK) return;
                if(!(value.invoke(icons.get(item)) instanceof SortedSet<?> buttons)) return;
                buttons.clear();
                info.invoke(p.thisObject,item);
                voice.invoke(p.thisObject,item);
                Trace.event("Recents phone list buttons="+buttons.size());
            }
        });
        Trace.event("Recents phone list ready");
    }

    // A direct intent lacks the selected history row. Never dial a
    // module reference as a number or trigger a Zalo call from an arbitrary intent.
    private static void guardDirect(ClassLoader cl) throws Exception {
        Method place=cl.loadClass("fb.d").getDeclaredMethod("i",String.class,cl.loadClass("fb.a"));
        if(place.getReturnType()!=void.class) return;
        XposedBridge.hookMethod(place,new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!WatchAddress.marked((String)p.args[0])) return;
                p.setResult(null);
                Trace.event("Recents stopped direct dialing of reference");
            }
        });
    }

    static void installBluetooth(ClassLoader cl) {
        try {
            // Install the HFP return path before providing a live watch reference.
            Class<?> service=cl.loadClass("com.android.bluetooth.hfp.HeadsetService");
            Method method=service.getDeclaredMethod("dialOutgoingCall",BluetoothDevice.class,String.class);
            if(method.getReturnType()!=boolean.class || !Context.class.isAssignableFrom(service))
                throw new NoSuchMethodException("dialOutgoingCall");
            XposedBridge.hookMethod(method,new XC_MethodHook(){
                protected void beforeHookedMethod(MethodHookParam p) {
                    String address=(String)p.args[1];
                    if(!WatchAddress.marked(address)) return;
                    // Suppress the PSTN attempt and let the stack finish its HFP request.
                    p.setResult(false);
                    if(p.args[0]!=null) WatchCalls.route((Context)p.thisObject,address,"hfp");
                }
            });
            Trace.event("Recents Bluetooth HFP ready");
            try { WatchCalls.bluetooth(cl); } catch(Throwable e) { Entry.error("Recents Bluetooth live unavailable",e); }
        } catch(Throwable e) { Entry.error("Recents unsupported HFP",e); }
    }

    static void watch(Context app) throws Exception {
        // Keep redial independent of the presence/timing of the log sync service.
        XposedHelpers.findAndHookMethod(TelecomManager.class,"placeCall",Uri.class,Bundle.class,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!(p.args[0] instanceof Uri uri)) return;
                String raw=uri.getSchemeSpecificPart();
                if(!WatchAddress.marked(raw)) return;
                p.setResult(null);
                WatchCalls.route(app,raw,"telecom");
            }
        });
    }

    // Both selection-based and incremental sync build this outgoing model. Do not edit
    // the provider, the source CallLog, or models constructed only for deletion.
    static void watchSync(ClassLoader cl) throws Exception {
        Class<?> model=cl.loadClass("com.samsung.android.companionapps.contacts.datamodel.SaContactB2LogRowModel");
        Class<?> log=cl.loadClass("com.samsung.android.companionapps.contacts.sdk.datamodel.CallLog");
        Field number=field(model,"number",String.class), type=field(model,"type",String.class);
        Field presentation=field(model,"presentation",String.class);
        Field cached=field(model,"cachedName",String.class), cnap=field(model,"cnapName",String.class);
        Field preferred=field(model,"preferredDisplayName",String.class);
        Field component=field(model,"subscriptionName",String.class), account=field(model,"subscriptionId",String.class);
        Field post=field(model,"postDialDigits",String.class);
        XposedBridge.hookMethod(model.getDeclaredConstructor(log),new XC_MethodHook(){
            private boolean reported;
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                if(p.hasThrowable()) return;
                Object row=p.thisObject;
                String raw=(String)number.get(row);
                if(!HistoryKey.marked(raw)) return;
                String name=HistoryKey.syncLabel(raw,(String)type.get(row),(String)presentation.get(row),
                        (String)cnap.get(row),(String)cached.get(row));
                if(name==null) { Trace.log("Recents watch row skipped"); return; }
                cached.set(row,name);
                cnap.set(row,name);
                preferred.set(row,name);
                // The phone-only ConnectionService cannot be resolved by Wear OS.
                // Never substitute a SIM component, telephone number or post-dial string.
                boolean local=HistoryKey.owner((String)component.get(row));
                if(local) {
                    component.set(row,"");
                    account.set(row,"");
                }
                post.set(row,"");
                String token=local && WatchCalls.ready()?WatchAddress.encode(raw):null;
                if(token!=null) number.set(row,token);
                String event="Recents watch copy name=true detached="+local+" framed="+(token!=null);
                if(!reported) { reported=true; Trace.event(event); }
                else Trace.log(event);
            }
        });
        // Some receivers retain the independent formatted number for display.
        // Keep the actual routing value only in the number field.
        Method json=model.getDeclaredMethod("toJson");
        if(json.getReturnType()==org.json.JSONObject.class) {
            XposedBridge.hookMethod(json,new XC_MethodHook(){
                protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                    if(!(p.getResult() instanceof org.json.JSONObject obj)) return;
                    String raw=obj.optString("number");
                    if(WatchAddress.decode(raw)==null || !"1".equals(obj.optString("presentation"))) return;
                    obj.put("formatted_number",Identity.APP);
                    Trace.log("Recents watch payload framed=true formatted=true");
                }
            });
        }
        Trace.event("Recents watch sync ready command="+WatchCalls.ready());
    }

    static void request(Context c,String alias) {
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
