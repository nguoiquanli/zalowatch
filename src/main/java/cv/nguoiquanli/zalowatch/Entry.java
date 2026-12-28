package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.telecom.*;
import java.lang.reflect.*;
import java.util.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    static final String HOST="com.zing.zalo";
    static SharedPreferences prefs;
    static boolean eligible(String version) {
        if(version==null) return false;
        var m=java.util.regex.Pattern.compile("^(\\d{1,4})[.](\\d{1,3})[.](\\d{1,3})(?:\\D.*)?$").matcher(version);
        if(!m.matches()) return false;
        int a=Integer.parseInt(m.group(1)), b=Integer.parseInt(m.group(2)), c=Integer.parseInt(m.group(3));
        return a>26 || a==26 && (b>11 || b==11 && c>=1);
    }
    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if(History.BLUETOOTH.equals(lp.packageName) && Build.VERSION.SDK_INT>=34) {
            History.installBluetooth(lp.classLoader);
            return;
        }
        if(History.DIALER.equals(lp.packageName) && lp.packageName.equals(lp.processName)
                && Build.VERSION.SDK_INT>=34) {
            History.installDialer();
            return;
        }
        if(WatchLink.PACKAGE.equals(lp.packageName) && Build.VERSION.SDK_INT>=34) {
            WatchCalls.install(lp.classLoader);
            try { History.watchSync(lp.classLoader); }
            catch(Throwable e) { error("Recents watch sync unavailable",e); }
            if(lp.packageName.equals(lp.processName)) Manager.install();
            return;
        }
        if(!HOST.equals(lp.packageName)||!HOST.equals(lp.processName)) return;
        XposedHelpers.findAndHookMethod(Application.class,"attach",Context.class,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                Context c=(Context)p.args[0];
                if(!HOST.equals(c.getPackageName()) || prefs!=null) return;
                try { start(c); } catch(Throwable t) { error("start",t); }
            }
        });
    }
    static void error(String where,Throwable t) {
        String s=where+" "+t.getClass().getSimpleName();
        Trace.log(s);
        XposedBridge.log("ZaloWatch "+s);
    }
    private static void start(Context c) throws Exception {
        PackageInfo info=c.getPackageManager().getPackageInfo(HOST,0);
        if(!eligible(info.versionName)||Build.VERSION.SDK_INT<34) return;
        prefs=c.getSharedPreferences("cv.zalowatch",0);
        Trace.init(c,prefs.getBoolean("debug",false));
        String session="Zalo "+info.versionName+" ("+info.getLongVersionCode()+") API "+Build.VERSION.SDK_INT;
        String stamp="v4:"+info.lastUpdateTime+":"+info.getLongVersionCode()+":"+c.getPackageCodePath();
        Properties map=new Properties();
        if(stamp.equals(prefs.getString("stamp",""))) {
            map.load(new java.io.StringReader(prefs.getString("hooks","")));
        } else {
            map=Discovery.scan(c.getPackageCodePath());
            java.io.StringWriter w=new java.io.StringWriter();
            map.store(w,null);
            prefs.edit().putString("hooks",w.toString()).putString("stamp",stamp).apply();
        }
        ClassLoader cl=c.getClassLoader();
        Trace.log(session);
        try {
            Class<?> svc=cl.loadClass("com.zing.zalo.comm.telecom.data.connection.CallConnectionService");
            Class<?> call=cl.loadClass(map.getProperty("connection"));
            if(!ConnectionService.class.isAssignableFrom(svc)||!Connection.class.isAssignableFrom(call))
                throw new IllegalArgumentException();
            Method gate=method(cl,map.getProperty("gate"));
            if(!Modifier.isStatic(gate.getModifiers()) || gate.getReturnType()!=boolean.class)
                throw new IllegalArgumentException();
            if(Build.VERSION.SDK_INT<37) {
                XposedBridge.hookMethod(gate,new XC_MethodHook(){
                    protected void afterHookedMethod(MethodHookParam p) {
                        if(p.hasThrowable()) return;
                        p.setResult(true);
                    }
                });
            }
            observe(svc,call,cl.loadClass(map.getProperty("repo")));
            try { History.enableLogging(); } catch(Throwable e) { error("History registration",e); }
            try {
                new CallerSession(c,cl,map);
                Trace.log("Zalo hooks ready "+map);
            } catch(Throwable e) { error("Incoming session",e); }
        } catch(Throwable e) { error("Telecom",e); }
    }
    static Method method(ClassLoader cl,String key,Class<?>... args) throws Exception {
        String[] parts=key.split("#");
        return cl.loadClass(parts[0]).getDeclaredMethod(parts[1],args);
    }
    private static void observe(Class<?> service,Class<?> call,Class<?> repo) {
        for(Class<?> type:new Class<?>[]{service,call,repo}) for(Method method:type.getDeclaredMethods()) {
            String name=method.getName();
            if(Modifier.isAbstract(method.getModifiers()) || type!=repo&&!name.startsWith("on")) continue;
            XposedBridge.hookMethod(method,new XC_MethodHook(){
                protected void afterHookedMethod(MethodHookParam p) {
                    if(name.equals("onCreateIncomingConnection") && p.getResult() instanceof Connection incoming
                            && p.thisObject instanceof Context context) {
                        Redial.bind(p.args,incoming);
                        WatchLink.observe(context,incoming);
                    }
                    if(name.equals("onCreateOutgoingConnection")) {
                        boolean created=!p.hasThrowable() && p.getResult() instanceof Connection outgoing
                                && outgoing.getState()!=Connection.STATE_DISCONNECTED;
                        Trace.event("Recents Zalo outgoing connection created="+created);
                    }
                    if(!Trace.active()) return;
                    String msg=type.getSimpleName()+"."+name;
                    if(p.hasThrowable()) msg+=" failed="+p.getThrowable().getClass().getSimpleName();
                    if(p.getResult() instanceof Connection conn) {
                        android.net.Uri uri=conn.getAddress();
                        String scheme=uri==null?"none":uri.getScheme();
                        if(!"tel".equalsIgnoreCase(scheme) && !"zalo".equalsIgnoreCase(scheme)
                                && !"sip".equalsIgnoreCase(scheme) && uri!=null) scheme="other";
                        msg+=" created="+Connection.stateToString(conn.getState())
                            +" scheme="+scheme+" addressPresentation="+conn.getAddressPresentation()
                            +" hasCallerName="+!android.text.TextUtils.isEmpty(conn.getCallerDisplayName())
                            +" namePresentation="+conn.getCallerDisplayNamePresentation();
                    }
                    if(p.thisObject instanceof Connection conn) msg+=" state="+Connection.stateToString(conn.getState());
                    for(Object arg:p.args) {
                        if(arg instanceof CallEndpoint ep) msg+=" endpoint="+ep.getEndpointType();
                        if(arg instanceof List<?> endpoints)
                            for(Object item:endpoints) if(item instanceof CallEndpoint ep) msg+=" available="+ep.getEndpointType();
                    }
                    Trace.log(msg);
                }
            });
        }
    }
}
