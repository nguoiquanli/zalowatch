package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.os.*;
import android.telecom.*;
import android.widget.Toast;

public class TestActivity extends Activity {
    private boolean debug, audio;
    private int mode;
    private static final String[] OPTIONS={"Kiểu Zalo (Zalo:Call)","Chỉ tên, bỏ địa chỉ","Tên và số +1 202-555-0147"};
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        debug=getIntent().getBooleanExtra("debug",true);
        android.widget.CheckBox logging=new android.widget.CheckBox(this);
        logging.setText("Ghi log cuộc gọi thử vào Download/ZaloWatch");
        logging.setChecked(debug);
        logging.setOnCheckedChangeListener((button,on)->debug=on);
        if(b!=null) {
            audio=b.getBoolean("audio");
            mode=b.getInt("mode");
            debug=b.getBoolean("debug");
            if(b.getBoolean("waiting")) { waiting=true; return; }
            logging.setChecked(debug);
        }
        android.widget.LinearLayout panel=new android.widget.LinearLayout(this);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad=(int)(18*getResources().getDisplayMetrics().density);
        panel.setPadding(pad,0,pad,0);
        android.widget.Spinner modes=new android.widget.Spinner(this);
        android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_item,OPTIONS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modes.setAdapter(adapter);
        modes.setSelection(mode);
        panel.addView(modes);
        panel.addView(logging);
        new AlertDialog.Builder(this).setTitle("Zalo Watch").setView(panel)
            .setMessage(TestService.NAME+"\n\nThử tên không dùng micro. Nếu chọn Ghi âm, khi nghe máy bạn sẽ nghe Blued 5 lần và micro sẽ ghi tối đa 30 giây vào Download/ZaloWatch, kể cả khi tắt log.")
            .setNegativeButton("Hủy",(d,i)->finish())
            .setOnCancelListener(d->finish())
            .setNeutralButton("Thử tên",(d,i)->begin(modes.getSelectedItemPosition(),false))
            .setPositiveButton("Ghi âm",(d,i)->begin(modes.getSelectedItemPosition(),true)).show();
    }
    private boolean waiting;
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("waiting",waiting);
        state.putBoolean("audio",audio);
        state.putBoolean("debug",debug);
        state.putInt("mode",mode);
    }
    private void begin(int selected,boolean record) {
        mode=selected;
        audio=record;
        if(granted()) { launch(); return; }
        waiting=true;
        requestPermissions(audio?new String[]{android.Manifest.permission.POST_NOTIFICATIONS,android.Manifest.permission.RECORD_AUDIO}
            :new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        waiting=false;
        if(request==1 && result.length>0 && granted()) launch();
        else fail(!audio?"Cần quyền thông báo.":"Cần quyền micro và thông báo để thử cuộc gọi.");
    }
    private boolean granted() {
        return checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==0
            && (!audio || checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0);
    }
    private void launch() {
        Trace.init(this,debug);
        Trace.log("Simulator started user="+android.os.Process.myUserHandle());
        try {
            TelecomManager tm=getSystemService(TelecomManager.class);
            PhoneAccountHandle h=new PhoneAccountHandle(new ComponentName(this,TestService.class),"WatchTest");
            tm.registerPhoneAccount(PhoneAccount.builder(h,"Zalo Watch")
                .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED).build());
            if(!tm.isIncomingCallPermitted(h)||TestService.current!=null||TrialUi.pending()) {
                fail("Telecom chưa cho phép cuộc gọi thử."); return;
            }
            Trace.log("Test registered, requesting incoming call");
            startForegroundService(new Intent(this,TrialUi.class).putExtra("mode",mode).putExtra("audio",audio));
            finish();
        } catch(Exception e) {
            TrialUi.report("Incoming request",e);
            if(TestService.current==null) TrialUi.close(this);
            fail("Telecom: "+e.getClass().getSimpleName());
        }
    }
    private void fail(String msg) {
        Trace.log(msg);
        Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
        finish();
    }
}
