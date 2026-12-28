package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.telecom.*;
import java.lang.reflect.*;
import java.util.*;
import de.robv.android.xposed.*;

/** Runs in Zalo. Only a trusted, explicit Recents action can obtain a one-shot native callback. */
final class Redial extends BroadcastReceiver {
    static final String ACTION="cv.nguoiquanli.zalowatch.CALL_BACK";
    private static final String REQUEST="com.zing.zalo.comm.telecom.REQUEST_ID";
    private static volatile Redial instance;
    private final HistoryStore records;
    private final Field login,uid;
    private final Method local;
    private final Class<?> handler;
    private final Map<String,Pending> staged=new HashMap<>();
    private final Set<String> attempts=new LinkedHashSet<>();
    private record Pending(long when,String account,String peer,String alias) {}
    private long last;
    private int requestCode;

    private Redial(Context c,Field account,Field peer,Method lookup,Class<?> activity) {
        records=new HistoryStore(c);
        login=account; uid=peer; local=lookup; handler=activity;
    }

    static void install(Context c,ClassLoader cl,Properties map,Method local,Field uid) throws Exception {
        String[] key=map.getProperty("login").split("#");
        Field login=cl.loadClass(key[0]).getDeclaredField(key[1]);
        login.setAccessible(true);
        Method callback=Entry.method(cl,map.getProperty("callback"),Intent.class);
        if(!Modifier.isStatic(login.getModifiers()) || login.getType()!=String.class || local==null
                || !Parcelable.class.isAssignableFrom(uid.getDeclaringClass())
                || !Activity.class.isAssignableFrom(callback.getDeclaringClass()))
            throw new IllegalArgumentException("callback");
        Redial receiver=new Redial(c,login,uid,local,callback.getDeclaringClass());
        c.registerReceiver(receiver,new IntentFilter(ACTION),Context.RECEIVER_EXPORTED);
        instance=receiver;
        XposedBridge.hookMethod(callback,new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p) {
                if(p.args[0] instanceof Intent i && i.getBooleanExtra(ACTION,false))
                    Trace.event("Recents Zalo voice handler reached");
            }
        });
    }

    static String stage(String id,String peer) throws Exception {
        Redial self=instance;
        if(self==null) return null;
        String account=(String)self.login.get(null);
        if(account==null || account.isBlank() || account.equals(peer)) return null;
        long now=SystemClock.elapsedRealtime();
        synchronized(self.staged) {
            self.staged.values().removeIf(x->now-x.when>15000);
            if(self.staged.size()>=8 || self.staged.containsKey(id)) return null;
            String alias=HistoryKey.create();
            self.staged.put(id,new Pending(now,account,peer,alias));
            return alias;
        }
    }

    private static String requestId(Bundle b) {
        if(b==null) return null;
        String id=b.getString(REQUEST);
        if(id!=null) return id;
        Bundle nested=b.getBundle(TelecomManager.EXTRA_INCOMING_CALL_EXTRAS);
        return nested==null?null:nested.getString(REQUEST);
    }

    static void bind(Object[] args,Connection call) {
        Redial self=instance;
        if(self==null) return;
        try {
            for(Object arg:args) if(arg instanceof ConnectionRequest r) {
                String id=requestId(r.getExtras());
                Pending item;
                synchronized(self.staged) { item=self.staged.remove(id); }
                Uri address=call.getAddress();
                if(item==null || !History.account(r.getAccountHandle()) || address==null
                        || !PhoneAccount.SCHEME_SIP.equals(address.getScheme())
                        || !item.alias.equals(HistoryKey.alias(address.getSchemeSpecificPart(),false))
                        || SystemClock.elapsedRealtime()-item.when>15000 || !item.account.equals(self.login.get(null))
                        || call.getAddressPresentation()!=TelecomManager.PRESENTATION_ALLOWED
                        || call.getState()!=Connection.STATE_RINGING) break;
                boolean bound=self.records.put(item.alias,item.account,item.peer);
                Trace.event("Recents SIP session stored="+bound);
                return;
            }
        } catch(Throwable e) { Entry.error("Recents verify",e); }
        Trace.log("Recents no verified request");
    }

    @Override public void onReceive(Context c,Intent i) {
        String from=getSentFromPackage();
        String source=History.source(from);
        if(source==null) return;
        try {
            long now=SystemClock.elapsedRealtime(), age=now-i.getLongExtra("sent",-1);
            String nonce=i.getStringExtra("nonce");
            ResultReceiver reply=i.getParcelableExtra("reply",ResultReceiver.class);
            if(reply==null || age<0 || age>5500 || nonce==null || attempts.contains(nonce)) return;
            String alias=i.getStringExtra("alias");
            String owner=(String)login.get(null);
            // A cold launch can register the receiver before Zalo has restored the login.
            if((owner==null || owner.isBlank()) && age<3500) return;
            attempts.add(nonce);
            if(attempts.size()>32) attempts.remove(attempts.iterator().next());
            String peer=records.peer(alias,owner);
            if(peer==null || (last!=0 && now-last<1800)) {
                Trace.event("Recents rejected missing, expired or different account");
                reply.send(0,null);
                return;
            }
            last=now;
            Object contact=local.invoke(null,peer,false);
            if(!(contact instanceof Parcelable profile) || !peer.equals(uid.get(contact))
                    || !owner.equals(login.get(null))) {
                Trace.event("Recents local peer unavailable");
                reply.send(0,null);
                return;
            }
            Intent action=new Intent("com.zing.zalo.action.NOTI_CALLBACK").setClass(c,handler)
                    .putExtra("contactProfile",profile).putExtra("callType",false).putExtra("sourceType",9)
                    .putExtra(ACTION,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            action.setIdentifier(nonce);
            PendingIntent target=PendingIntent.getActivity(c,++requestCode,action,
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_ONE_SHOT);
            Bundle result=new Bundle();
            result.putParcelable("target",target);
            reply.send(1,result);
            Trace.event("Recents verified source="+source);
        } catch(Throwable e) { Entry.error("Recents callback",e); }
    }
}
