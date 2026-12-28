package cv.nguoiquanli.zalowatch;

import android.content.Context;
import android.net.Uri;
import android.telecom.Call;
import android.telecom.PhoneAccount;
import android.telecom.TelecomManager;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Watch-specific transport. Neither the phone's Telecom handle nor its history is rewritten. */
final class WatchCalls {
    private static final String SERVICE="com.samsung.android.companionapps.callservice.";
    private static volatile boolean commandReady;
    static boolean ready() { return commandReady; }

    static void install(ClassLoader cl) {
        try {
            // /w_callservice/dial -> requestCallForCompanion -> startActivity(CALL_PRIVILEGED).
            // Consume only the request, letting CallServiceCommandDial clear its data item.
            Class<?> owner=cl.loadClass(SERVICE+"command.CallServiceCommandManager");
            Method request=owner.getDeclaredMethod("requestCallForCompanion",String.class,int.class);
            Field context=History.field(owner,"mContext",Context.class);
            if(request.getReturnType()!=void.class) throw new NoSuchMethodException("requestCallForCompanion");
            XposedBridge.hookMethod(request,new XC_MethodHook(){
                protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                    String raw=(String)p.args[0];
                    if(!WatchAddress.marked(raw)) return;
                    p.setResult(null);
                    route((Context)context.get(p.thisObject),raw,"companion");
                }
            });
            commandReady=true;
            Trace.event("Recents companion command ready");
        } catch(Throwable e) { Entry.error("Recents companion command unavailable",e); return; }

        try {
            Class<?> listener=cl.loadClass(SERVICE+"call.CallServiceCallsManagerListener");
            Method number=listener.getDeclaredMethod("getNumber",Call.Details.class);
            if(number.getReturnType()!=String.class) throw new NoSuchMethodException("getNumber");
            XposedBridge.hookMethod(number,new XC_MethodHook(){
                protected void afterHookedMethod(MethodHookParam p) {
                    if(p.hasThrowable() || !(p.getResult() instanceof String raw)) return;
                    String value=live((Call.Details)p.args[0],raw);
                    if(value==null) return;
                    p.setResult(value);
                    Trace.log("Recents live reference via companion");
                }
            });
        } catch(Throwable e) { Entry.error("Recents companion live unavailable",e); }
    }

    // The post-call UI uses the live handle, not the call log synchronized later.
    // Only expose this form after the corresponding dial consumer is installed.
    static void bluetooth(ClassLoader cl) throws Exception {
        Class<?> call=cl.loadClass("com.android.bluetooth.telephony.BluetoothCall");
        Method handle=call.getDeclaredMethod("getHandle"), details=call.getDeclaredMethod("getDetails");
        if(handle.getReturnType()!=Uri.class || details.getReturnType()!=Call.Details.class)
            throw new NoSuchMethodException("BluetoothCall");
        details.setAccessible(true);
        XposedBridge.hookMethod(handle,new XC_MethodHook(){
            private boolean reported;
            protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                if(!(p.getResult() instanceof Uri uri) || !PhoneAccount.SCHEME_SIP.equals(uri.getScheme())) return;
                String value=live((Call.Details)details.invoke(p.thisObject),uri.getSchemeSpecificPart());
                if(value==null) return;
                p.setResult(Uri.fromParts(PhoneAccount.SCHEME_TEL,value,null));
                if(!reported) { reported=true; Trace.event("Recents live reference via Bluetooth"); }
            }
        });
    }

    private static String live(Call.Details d,String raw) {
        if(d==null || !History.account(d.getAccountHandle())
                || d.getHandlePresentation()!=TelecomManager.PRESENTATION_ALLOWED) return null;
        Uri handle=d.getHandle();
        if(handle==null || !PhoneAccount.SCHEME_SIP.equals(handle.getScheme())
                || !handle.getSchemeSpecificPart().equals(raw)) return null;
        return WatchAddress.encode(raw);
    }

    static void route(Context context,String raw,String path) {
        String key=WatchAddress.resolve(raw);
        Trace.event("Recents watch command path="+path+" complete="+(key!=null));
        if(key!=null && context!=null) History.request(context,key);
    }
}
