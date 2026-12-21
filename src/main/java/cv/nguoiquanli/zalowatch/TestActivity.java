package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.os.*;
import android.telecom.*;
import android.widget.Toast;

public class TestActivity extends Activity {
    private boolean debug;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        debug=getIntent().getBooleanExtra("debug",true);
        android.widget.CheckBox logging=new android.widget.CheckBox(this);
        logging.setText("Ghi log cuộc gọi thử vào Download/ZaloWatch");
        logging.setChecked(debug);
        logging.setOnCheckedChangeListener((button,on)->debug=on);
        new AlertDialog.Builder(this).setTitle("Zalo Watch").setView(logging)
            .setMessage(TestService.NAME+" · "+TestService.NUMBER+"\n\nKhi bạn nghe máy, Zalo Watch sẽ phát Blued 5 lần và ghi micro trong tối đa 30 giây. Hãy trả lời sau tiếng nhạc. Cúp máy để dừng sớm.\n\nBản ghi M4A được lưu trong Download/ZaloWatch kể cả khi tắt log. Không gọi ra ngoài.")
            .setNegativeButton("Hủy",(d,i)->finish())
            .setOnCancelListener(d->finish())
            .setPositiveButton("Thử và ghi âm",(d,i)->{
                if(!granted())
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS,android.Manifest.permission.RECORD_AUDIO},1);
                else launch();
            }).show();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if(request==1 && result.length>0 && granted()) launch();
        else fail("Cần quyền micro và thông báo để thử cuộc gọi.");
    }
    private boolean granted() {
        return checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==0
            && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0;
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
            startForegroundService(new Intent(this,TrialUi.class));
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
