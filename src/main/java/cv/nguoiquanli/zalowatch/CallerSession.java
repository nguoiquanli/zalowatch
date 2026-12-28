package cv.nguoiquanli.zalowatch;

import android.net.Uri;
import android.telecom.PhoneAccount;
import android.os.SystemClock;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import de.robv.android.xposed.*;

/** Optional for one-to-one incoming calls. Never hooks Telecom globally. */
final class CallerSession {
    private record Peer(int callId,long peer,String display,long time,WeakReference<Object> profile) {}
    private final AtomicReference<Peer> recent=new AtomicReference<>();
    private final Field profile,uid,display,peer,callId;

    private static Field field(ClassLoader cl,Properties map,String key,Class<?> type) throws Exception {
        String[] pair=map.getProperty(key).split("#");
        Field f=cl.loadClass(pair[0]).getDeclaredField(pair[1]);
        if(Modifier.isStatic(f.getModifiers()) || type!=null && f.getType()!=type)
            throw new IllegalArgumentException(key);
        f.setAccessible(true);
        return f;
    }
    CallerSession(android.content.Context context,ClassLoader cl,Properties map) throws Exception {
        profile=field(cl,map,"profile",null);
        peer=field(cl,map,"peer",long.class);
        callId=field(cl,map,"callId",int.class);
        uid=field(cl,map,"uid",String.class);
        display=field(cl,map,"display",String.class);
        if(profile.getType()!=uid.getDeclaringClass() || profile.getType()!=display.getDeclaringClass()
                || peer.getDeclaringClass()!=callId.getDeclaringClass())
            throw new IllegalArgumentException("types");
        Method update=Entry.method(cl,map.getProperty("update"),peer.getDeclaringClass());
        if(update.getDeclaringClass()!=profile.getDeclaringClass() || update.getReturnType()!=void.class)
            throw new IllegalArgumentException("update");
        Method lookup=map.containsKey("local")?Entry.method(cl,map.getProperty("local"),String.class,boolean.class):null;
        Method local=lookup!=null && Modifier.isStatic(lookup.getModifiers()) && lookup.getReturnType()==profile.getType()
            ?lookup:null;
        if(local!=null) local.setAccessible(true);
        try { Redial.install(context,cl,map,local,uid); }
        catch(Throwable e) { Entry.error("Install callback",e); }
        Constructor<?> request=cl.loadClass(map.getProperty("request")).getDeclaredConstructor(
                String.class,String.class,Uri.class,boolean.class,boolean.class);

        XposedBridge.hookMethod(update,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                recent.set(null);
                if(p.hasThrowable()) return;
                try {
                    Object contact=profile.get(p.thisObject);
                    if(contact==null) return;
                    long key=peer.getLong(p.args[0]);
                    if(key<=0 || !Long.toString(key).equals(uid.get(contact))) return;
                    recent.set(new Peer(callId.getInt(p.args[0]),key,(String)display.get(contact),
                            SystemClock.elapsedRealtime(),new WeakReference<>(contact)));
                } catch(Throwable e) { Entry.error("Profile match",e); }
            }
        });
        XposedBridge.hookMethod(request,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!Boolean.TRUE.equals(p.args[3])) return;
                Peer info=recent.getAndSet(null);
                try {
                    String request=(String)p.args[0];
                    Uri address=(Uri)p.args[2];
                    Object contact=info==null?null:info.profile.get();
                    if(contact==null || address==null || !Identity.matches(info.callId,info.peer,
                            (String)uid.get(contact),info.display,request,(String)p.args[1],
                            SystemClock.elapsedRealtime()-info.time,true,address.toString())) {
                        Trace.log("Recents unverified call, keeping native Zalo address");
                        return;
                    }
                    // Change the address before both addNewIncomingCall and Connection.setAddress.
                    // No access to the phone field, even when the old sharing toggle was enabled.
                    String key=Redial.stage(request,Long.toString(info.peer));
                    if(key!=null) p.args[2]=Uri.fromParts(PhoneAccount.SCHEME_SIP,key,null);
                    Trace.log("Recents verified session sip="+(key!=null));
                } catch(Throwable e) { Entry.error("Prepare callback address",e); }
            }
        });
    }
}
