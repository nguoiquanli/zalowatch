package cv.nguoiquanli.zalowatch;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.widget.Toast;

/** Local test only. Never loaded into the Zalo process. */
final class TrialAudio {
    private final Context app;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private MediaRecorder mic;
    private MediaPlayer player;
    private Uri output;
    private String name;
    private boolean started,closed;
    private int count;

    TrialAudio(Context c) { app=c.getApplicationContext(); }

    void start() {
        if(closed || mic!=null) return;
        try {
            name="Reply-"+System.currentTimeMillis()+".m4a";
            ContentValues v=new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
            v.put(MediaStore.MediaColumns.MIME_TYPE,"audio/mp4");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/ZaloWatch/");
            v.put(MediaStore.MediaColumns.IS_PENDING,1);
            output=app.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
            if(output==null) throw new java.io.IOException("No recording destination");
            mic=new MediaRecorder(app);
            mic.setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION);
            mic.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mic.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mic.setAudioChannels(1);
            mic.setAudioSamplingRate(16000);
            mic.setAudioEncodingBitRate(48000);
            mic.setMaxDuration(32000);
            mic.addOnRoutingChangedListener((AudioRouting.OnRoutingChangedListener)r->routes(),timer);
            mic.setOnErrorListener((r,what,extra)->{
                if(mic==r) {
                    Trace.log("Recorder failure "+what+"/"+extra);
                    finishMic(false);
                }
            });
            try(ParcelFileDescriptor fd=app.getContentResolver().openFileDescriptor(output,"rw")) {
                mic.setOutputFile(fd.getFileDescriptor());
                mic.prepare();
            }
            mic.start();
            started=true;
            Trace.log("Recording "+name);
        } catch(Exception e) {
            TrialUi.report("Record start",e);
            finishMic(false);
        }
        timer.postDelayed(this::play,1200);
        timer.postDelayed(this::routes,2500);
        timer.postDelayed(this::routes,10500);
    }

    private void play() {
        if(closed || count>=5) return;
        try(AssetFileDescriptor fd=app.getResources().openRawResourceFd(R.raw.blued)) {
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            player.setOnErrorListener((p,w,e)->{
                Trace.log("Blued playback failure "+w+"/"+e);
                releasePlayer();
                return true;
            });
            player.setOnPreparedListener(p->{ if(!closed && player==p) next(); });
            player.setOnCompletionListener(p->{
                if(closed || player!=p) return;
                Trace.log("Blued completed "+count+"/5");
                if(count==5) {
                    releasePlayer();
                    Trace.log("Playback finished, reply window open");
                } else timer.postDelayed(this::next,550);
            });
            player.prepareAsync();
        } catch(Exception e) {
            TrialUi.report("Blued prepare",e);
            releasePlayer();
        }
    }
    private void next() {
        if(closed||player==null) return;
        try {
            player.start();
            Trace.log("Blued playing "+(++count)+"/5");
            timer.postDelayed(this::routes,300);
        } catch(Exception e) { TrialUi.report("Blued start",e); releasePlayer(); }
    }
    private static String device(AudioDeviceInfo d) {
        if(d==null) return "unknown";
        String type=switch(d.getType()) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BT_SCO";
            case AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE_HEADSET";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BT_A2DP";
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "PHONE_EARPIECE";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "PHONE_SPEAKER";
            case AudioDeviceInfo.TYPE_BUILTIN_MIC -> "PHONE_MIC";
            default -> "type"+d.getType();
        };
        return type+"#"+d.getId()+"("+d.getProductName()+")";
    }
    void routes() {
        if(closed || !Trace.active()) return;
        try {
            String in=started?device(mic.getRoutedDevice()):"off";
            String out=player!=null&&player.isPlaying()?device(player.getRoutedDevice()):"idle";
            AudioManager audio=app.getSystemService(AudioManager.class);
            AudioRecordingConfiguration cfg=started?mic.getActiveRecordingConfiguration():null;
            Trace.log("Route input="+in+" output="+out+" communication="+device(audio.getCommunicationDevice())
                +" muted="+audio.isMicrophoneMute()+" silenced="+(cfg==null?"unknown":cfg.isClientSilenced())
                +" peak="+(started?mic.getMaxAmplitude():0));
        } catch(Exception e) { TrialUi.report("Route",e); }
    }
    private void releasePlayer() {
        if(player!=null) { player.release(); player=null; }
    }
    private void finishMic(boolean save) {
        boolean ok=false;
        try {
            if(started) { mic.stop(); ok=save; }
        } catch(Exception e) { TrialUi.report("Recorder stop",e); }
        finally {
            started=false;
            if(mic!=null) { mic.release(); mic=null; }
        }
        try {
            if(output!=null && ok) {
                ContentValues v=new ContentValues();
                v.put(MediaStore.MediaColumns.IS_PENDING,0);
                ok=app.getContentResolver().update(output,v,null,null)>0;
            }
            if(!ok && output!=null) app.getContentResolver().delete(output,null,null);
        } catch(Exception e) { ok=false; TrialUi.report("Recording save",e); }
        output=null;
        Trace.log(ok?"Saved Download/ZaloWatch/"+name:"Recording unavailable");
        Toast.makeText(app,ok?"Đã lưu Download/ZaloWatch/"+name:"Không lưu được bản ghi thử",Toast.LENGTH_LONG).show();
    }
    void close() {
        if(closed) return;
        routes();
        closed=true;
        timer.removeCallbacksAndMessages(null);
        releasePlayer();
        if(mic!=null || output!=null) finishMic(true);
    }
}
