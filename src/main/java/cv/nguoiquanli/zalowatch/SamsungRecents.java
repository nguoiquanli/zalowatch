package cv.nguoiquanli.zalowatch;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import static cv.nguoiquanli.zalowatch.History.field;

/** One UI 8 Phone 15.9.66.7. Change only the presentation of a selected call.
 * Never change the address in BaseCallLog, the system account list or a contact. */
final class SamsungRecents {
    private final Class<?> row;
    private final Field id,type,number,presentation,component,cnap,cached;

    private SamsungRecents(ClassLoader cl) throws Exception {
        row=cl.loadClass("Pb.g");
        id=field(row,"a",long.class);
        type=field(row,"b",int.class);
        number=field(row,"d",String.class);
        presentation=field(row,"e",int.class);
        component=field(row,"v",String.class);
        cnap=field(row,"I",String.class);
        cached=field(row,"k",String.class);
    }

    static void install(Application app) throws Exception {
        ClassLoader cl=app.getClassLoader();
        SamsungRecents hooks=new SamsungRecents(cl);
        try { hooks.labels(cl); } catch(Throwable e) { Entry.error("Recents labels unavailable",e); }
        try { hooks.expanded(cl); } catch(Throwable e) { Entry.error("Recents expanded label unavailable",e); }
        try { hooks.detail(app,cl); } catch(Throwable e) { Entry.error("Recents card unavailable",e); }
    }

    private boolean visible(Object r) throws IllegalAccessException {
        return r!=null && HistoryKey.alias((String)number.get(r),false)!=null
                && presentation.getInt(r)==1 && id.getLong(r)>0 && HistoryKey.incoming(type.getInt(r));
    }

    private String caller(Object r) throws IllegalAccessException {
        return HistoryKey.display((String)cnap.get(r),(String)cached.get(r));
    }

    private void labels(ClassLoader cl) throws Exception {
        // Samsung's OCP lookup treats a self-managed service outside its list as uninstalled.
        Method appName=cl.loadClass("V6.e").getDeclaredMethod("b",row);
        if(appName.getReturnType()!=String.class) throw new NoSuchMethodException("OCP label");
        XposedBridge.hookMethod(appName,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                if(visible(p.args[0])) p.setResult(Identity.APP);
            }
        });
        Method name=cl.loadClass("t6.f").getDeclaredMethod("h",row,cl.loadClass("q6.e"));
        if(name.getReturnType()!=String.class) throw new NoSuchMethodException("caller");
        XposedBridge.hookMethod(name,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                if(p.hasThrowable() || !visible(p.args[0])) return;
                String text=(String)p.getResult();
                if(Identity.label(text)==null || HistoryKey.containsReference(text))
                    p.setResult(caller(p.args[0]));
            }
        });
        Trace.event("Recents phone labels ready");
    }

    private void expanded(ClassLoader cl) throws Exception {
        Class<?> layout=cl.loadClass("com.samsung.android.dialer.calllog.view.widget.CallLogItemLayout");
        Class<?> item=cl.loadClass("q6.e"), group=cl.loadClass("Pb.j");
        Field source=field(item,"a",group);
        Method selected=group.getDeclaredMethod("b");
        Method bind=layout.getDeclaredMethod("t",item,boolean.class);
        if(!View.class.isAssignableFrom(layout) || bind.getReturnType()!=boolean.class
                || selected.getReturnType()!=row) throw new NoSuchMethodException("expanded row");
        selected.setAccessible(true);
        XposedBridge.hookMethod(bind,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                if(p.hasThrowable() || p.args[0]==null) return;
                Object rows=source.get(p.args[0]);
                if(rows==null) return;
                Object r=selected.invoke(rows);
                if(visible(r)) mask((View)p.thisObject,caller(r));
            }
        });
        // The collapsed label may be bound independently after the expanded view.
        Method sub=layout.getDeclaredMethod("setSubText",String.class);
        if(sub.getReturnType()==void.class) XposedBridge.hookMethod(sub,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) {
                if(HistoryKey.containsReference((String)p.args[0])) p.args[0]=Identity.APP;
            }
        });
    }

    // Some variants reformat the selected address directly when expanding a row.
    // Only touch rendered labels on this item. Keep S6.g.q() intact for selection.
    private static void mask(View v,String name) {
        if(v instanceof TextView text && HistoryKey.containsReference(text.getText().toString()))
            text.setText(Identity.APP);
        CharSequence description=v.getContentDescription();
        if(description!=null && HistoryKey.containsReference(description.toString()))
            v.setContentDescription(name+", "+Identity.APP);
        if(v instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++) mask(group.getChildAt(i),name);
    }

    private void detail(Application app,ClassLoader cl) throws Exception {
        Class<?> presenter=cl.loadClass("a6.j");
        Field current=field(presenter,"P",row), selection=field(presenter,"y",String.class);
        Method click=presenter.getDeclaredMethod("Z",int.class);
        if(click.getReturnType()!=void.class) throw new NoSuchMethodException("call action");

        // Install the consumer first. The default Samsung voice icon sends action 1
        // via f6.y -> o.k.D(null, action) -> a6.j.Z. Never forward an alias to SIM.
        XposedBridge.hookMethod(click,new XC_MethodHook(){
            protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                int action=(int)p.args[0];
                if(action<1 || action>3) return;
                Object r=current.get(p.thisObject);
                String chosen=(String)selection.get(p.thisObject);
                String raw=r==null?null:(String)number.get(r);
                String service=r==null?null:(String)component.get(r);
                if(!HistoryKey.marked(raw) && !HistoryKey.marked(chosen) && !HistoryKey.owner(service)) return;
                p.setResult(null);
                if(r!=null && HistoryKey.detail(action,service,raw,chosen,id.getLong(r),
                        type.getInt(r),presentation.getInt(r))==HistoryKey.Action.CALLBACK) {
                    Trace.event("Recents phone detail selected");
                    History.request(app,HistoryKey.alias(raw,false));
                } else Trace.event("Recents stopped unverified detail");
            }
        });

        Class<?> generator=cl.loadClass("c6.h"), card=cl.loadClass("h6.f"), icon=cl.loadClass("h6.c");
        Field item=field(generator,"m",row);
        Method build=generator.getDeclaredMethod("b"), voice=generator.getDeclaredMethod("f");
        if(build.getReturnType()!=Object.class || voice.getReturnType()!=icon)
            throw new NoSuchMethodException("communication card");
        voice.setAccessible(true);
        Field res=field(icon,"a",int.class), intent=field(icon,"c",android.content.Intent.class);
        Field description=field(icon,"d",String.class), action=field(icon,"e",int.class);
        Field enabled=field(icon,"f",boolean.class), hold=field(icon,"g",boolean.class);
        Field title=field(card,"a",String.class), subtitle=field(card,"b",String.class);
        Field display=field(card,"c",String.class), accessible=field(card,"u",String.class);
        Field[] extraLabels={field(card,"d",String.class),field(card,"g",String.class),
                field(card,"h",String.class),field(card,"i",String.class),field(card,"j",String.class)};
        Field valid=field(card,"l",boolean.class), count=field(card,"t",int.class);
        Field[] buttons=new Field[7];
        for(int i=0;i<buttons.length;i++) buttons[i]=field(card,String.valueOf((char)('m'+i)),icon);
        XposedBridge.hookMethod(build,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                Object result=p.getResult(), r=item.get(p.thisObject);
                if(!card.isInstance(result) || !visible(r)) return;
                String name=caller(r);
                title.set(result,name);
                subtitle.set(result,Identity.APP);
                display.set(result,"");
                for(Field label:extraLabels)
                    if(HistoryKey.containsReference((String)label.get(result))) label.set(result,"");
                accessible.set(result,name+", "+Identity.APP);
                Object call=voice.invoke(p.thisObject);
                if(call==null || res.getInt(call)<=0 || action.getInt(call)!=1 || intent.get(call)!=null) {
                    Trace.event("Recents unsupported voice icon");
                    return;
                }
                description.set(call,"Gọi lại bằng Zalo");
                enabled.setBoolean(call,true);
                hold.setBoolean(call,false);
                valid.setBoolean(result,true);
                buttons[0].set(result,call);
                for(int i=1;i<buttons.length;i++) buttons[i].set(result,null);
                count.setInt(result,1);
                Trace.event("Recents phone detail voice ready");
            }
        });
        Trace.event("Recents phone detail ready");
    }
}
