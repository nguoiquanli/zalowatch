package cv.nguoiquanli.zalowatch;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.*;

final class Trace {
    private static final ExecutorService writer=Executors.newSingleThreadExecutor();
    private static volatile Context app;
    private static volatile boolean enabled;
    private static Uri file;
    static void event(String msg) {
        log(msg);
        de.robv.android.xposed.XposedBridge.log("ZaloWatch "+msg);
    }
    static void init(Context context,boolean on) {
        app=context.getApplicationContext();
        if(app==null) app=context;
        enabled=on;
    }
    static void set(boolean on) { enabled=on; }
    static boolean active() { return enabled; }
    static void log(String event) {
        if(!enabled || app==null) return;
        String line=Instant.now()+" "+event+"\n";
        writer.execute(()->{
            try {
                ContentResolver r=app.getContentResolver();
                if(file==null) {
                    ContentValues v=new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME,"ZW-"+app.getPackageName()+"-"+System.currentTimeMillis()+".txt");
                    v.put("mime_type","text/plain");
                    v.put("relative_path",Environment.DIRECTORY_DOWNLOADS+"/ZaloWatch/");
                    file=r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
                    if(file==null) throw new IOException();
                }
                try(OutputStream out=r.openOutputStream(file,"wa")) {
                    out.write(line.getBytes(StandardCharsets.UTF_8));
                }
            } catch(Exception e) {
                file=null;
                android.util.Log.w("ZaloWatch","Download log failed: "+e.getClass().getSimpleName());
            }
        });
    }
}
