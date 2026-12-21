package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;
import de.robv.android.xposed.*;

final class Profile {
    private static final String LABEL="Zalo Watch";
    private static WeakReference<Activity> screen=new WeakReference<>(null);
    private static final List<WeakReference<Object>> rows=new ArrayList<>();
    private static synchronized boolean ours(Object item) {
        rows.removeIf(r->r.get()==null);
        for(var r:rows) if(r.get()==item) return true;
        return false;
    }
    static void install(Context c,ClassLoader cl,Properties map) throws Exception {
        Class<?> model=cl.loadClass(map.getProperty("item"));
        Method click=Entry.method(cl,map.getProperty("click"),model);
        Class<?> tab=cl.loadClass(map.getProperty("list").split("#")[0]);
        Method list=Entry.method(cl,map.getProperty("list"),tab);
        if(click.getReturnType()!=void.class || !List.class.isAssignableFrom(list.getReturnType())) return;
        Constructor<?> ctor=Arrays.stream(model.getDeclaredConstructors()).filter(k->{
            Class<?>[] a=k.getParameterTypes();
            return a.length==5 && a[1]==int.class && a[2]==String.class && a[3]==int.class && a[4]==int.class;
        }).findFirst().orElseThrow();
        ctor.setAccessible(true);
        Field id=Arrays.stream(model.getDeclaredFields()).filter(f->!Modifier.isStatic(f.getModifiers())
                && f.getType()==ctor.getParameterTypes()[0]).findFirst().orElseThrow();
        id.setAccessible(true);
        XposedBridge.hookMethod(Activity.class.getDeclaredMethod("onResume"),new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                Activity a=(Activity)p.thisObject;
                if(Entry.HOST.equals(a.getPackageName())) screen=new WeakReference<>(a);
            }
        });
        XposedBridge.hookMethod(click,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                if(!ours(p.args[0])) return;
                p.setResult(null);
                Activity a=screen.get();
                if(a!=null&&!a.isFinishing()&&!a.isDestroyed()) a.runOnUiThread(()->show(a));
            }
        });
        XposedBridge.hookMethod(list,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) {
                if(!(p.getResult() instanceof ArrayList<?> original)) return;
                try {
                    Object sample=null;
                    for(Object row:original) {
                        if(ours(row)) return;
                        if(model.isInstance(row)&&id.get(row)!=null) sample=row;
                    }
                    if(sample==null) return;
                    Object row=ctor.newInstance(id.get(sample),android.R.drawable.ic_menu_recent_history,LABEL,0,24);
                    synchronized(Profile.class) { rows.add(new WeakReference<>(row)); }
                    ArrayList<Object> copy=new ArrayList<>(original);
                    copy.add(Math.min(2,copy.size()),row);
                    p.setResult(copy);
                    Trace.log("Profile row inserted");
                } catch(Throwable t) { Entry.error("row",t); }
            }
        });
        // Use the native list instead of the remote full-tab layout.
        if(map.containsKey("layout")) {
            Method layout=Entry.method(cl,map.getProperty("layout"));
            if(layout.getDeclaringClass()==tab && layout.getReturnType()==boolean.class)
                XposedBridge.hookMethod(layout,XC_MethodReplacement.returnConstant(false));
        }
    }
    private static void show(Activity a) {
        Switch debug=new Switch(a);
        int pad=(int)(24*a.getResources().getDisplayMetrics().density);
        debug.setPadding(pad,pad/2,pad,pad/2);
        debug.setText("Ghi log debug");
        debug.setChecked(Trace.active());
        debug.setOnCheckedChangeListener((v,on)->{
            Entry.prefs.edit().putBoolean("debug",on).apply();
            Trace.set(on);
            if(on) Trace.log(Entry.session);
        });
        new AlertDialog.Builder(a).setTitle(LABEL)
            .setMessage(Entry.status+"\n"+(Trace.failed?"Lỗi ghi log":"Download/ZaloWatch")
                +"\n\nCuộc gọi thử dùng Telecom riêng, không liên lạc với người khác.")
            .setView(debug).setNegativeButton("Đóng",null)
            .setPositiveButton("Giả lập cuộc gọi",(d,i)->{
                try {
                    Trace.log("Simulator launch MAIN user="+android.os.Process.myUserHandle());
                    ComponentName target=new ComponentName(Entry.MODULE,Entry.MODULE+".TestActivity");
                    a.startActivity(Intent.makeMainActivity(target).putExtra("debug",Trace.active()));
                } catch(RuntimeException e) {
                    Entry.error("Simulator MAIN",e);
                    try {
                        IntentSender sender=a.getPackageManager().getLaunchIntentSenderForPackage(Entry.MODULE);
                        a.startIntentSender(sender,new Intent().putExtra("debug",Trace.active()),0,0,0);
                        Trace.log("Simulator requested via package launch sender");
                    } catch(Exception fallback) {
                        Entry.error("Simulator launch sender",fallback);
                        new AlertDialog.Builder(a).setTitle(LABEL)
                            .setMessage("Hãy mở biểu tượng Zalo Watch trên điện thoại để thử cuộc gọi. Kiểm tra Zalo và module có cùng hồ sơ người dùng.")
                            .setPositiveButton("Đóng",null).show();
                    }
                }
            }).show();
    }
}
