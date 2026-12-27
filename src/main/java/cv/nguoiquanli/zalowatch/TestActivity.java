package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.os.*;
import android.telecom.*;
import android.widget.Toast;

public class TestActivity extends Activity {
    private boolean debug, audio;
    private int mode=3;
    private android.widget.EditText number;
    private String digits;
    private static final String[] OPTIONS={"Kiểu Zalo (Zalo:Call)","Chỉ tên, bỏ địa chỉ","Tên và số +1 202-555-0147","Đối chiếu nguồn tên","Số đã lưu trong danh bạ","Thẻ tên trước cuộc gọi 4 giây"};
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        debug=getIntent().getBooleanExtra("debug",WatchLink.settings(this).getBoolean("debug",false));
        android.widget.CheckBox logging=new android.widget.CheckBox(this);
        logging.setText("Ghi log cuộc gọi thử vào Download/ZaloWatch");
        logging.setChecked(debug);
        logging.setOnCheckedChangeListener((button,on)->{debug=on; WatchLink.settings(this).edit().putBoolean("debug",on).apply();});
        if(b!=null) {
            audio=b.getBoolean("audio");
            mode=b.getInt("mode",3);
            digits=b.getString("digits");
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
        number=new android.widget.EditText(this);
        number.setHint("Số liên hệ thử đã đồng bộ");
        number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        number.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        number.setText(digits);
        number.setVisibility(mode==4?android.view.View.VISIBLE:android.view.View.GONE);
        modes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View v,int i,long id) {
                mode=i;
                number.setVisibility(i==4?android.view.View.VISIBLE:android.view.View.GONE);
            }
        });
        panel.addView(number);
        panel.addView(logging);
        android.widget.CheckBox wear=new android.widget.CheckBox(this);
        wear.setText("Gửi tên thử tới Zalo Watch trên Wear OS");
        wear.setChecked(WatchLink.settings(this).getBoolean("wearEnabled",false));
        wear.setOnCheckedChangeListener((v,on)->WatchLink.settings(this).edit().putBoolean("wearEnabled",on).apply());
        panel.addView(wear);
        android.widget.TextView status=new android.widget.TextView(this);
        status.setText(WatchLink.status(this));
        panel.addView(status);
        new AlertDialog.Builder(this).setTitle("Zalo Watch").setView(panel)
            .setMessage(TestService.NAME+"\nChỉ mô phỏng cuộc gọi đến, không quay số. Thử tên không dùng micro. Nếu chọn Ghi âm, khi nghe máy bạn sẽ nghe Blued 5 lần và micro sẽ ghi tối đa 30 giây vào Download/ZaloWatch, kể cả khi tắt log.")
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
        if(waiting && mode==4) state.putString("digits",digits);
    }
    private void begin(int selected,boolean record) {
        mode=selected;
        audio=record;
        if(mode==4) {
            digits=number.getText().toString().replaceAll("[ ()-]","");
            if(!digits.matches("[+]?[0-9]{7,15}")) {
                fail("Nhập số điện thoại thử từ 7 đến 15 chữ số."); return;
            }
        } else digits=null;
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
            if(TestService.current!=null || TrialUi.pending()) { fail("Đang có cuộc gọi thử."); return; }
            boolean probe=mode==3 || mode==4;
            int caps=PhoneAccount.CAPABILITY_SELF_MANAGED;
            if(probe) caps|=PhoneAccount.CAPABILITY_CALL_SUBJECT;
            tm.registerPhoneAccount(PhoneAccount.builder(h,probe?"ZW Account":"Zalo Watch")
                .setCapabilities(caps).build());
            if(probe) {
                try {
                PhoneAccount actual=tm.getPhoneAccount(h);
                Trace.log("Probe label retained="+(actual!=null && "ZW Account".contentEquals(String.valueOf(actual.getLabel()))));
                } catch(SecurityException e) { Trace.log("Probe label unavailable"); }
            }
            if(!tm.isIncomingCallPermitted(h)||TestService.current!=null||TrialUi.pending()) {
                fail("Telecom chưa cho phép cuộc gọi thử."); return;
            }
            Trace.log("Test registered, requesting incoming call");
            startForegroundService(new Intent(this,TrialUi.class).putExtra("digits",digits).putExtra("mode",mode).putExtra("audio",audio));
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
