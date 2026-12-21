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
        debug=getIntent().getBooleanExtra("debug",false);
        android.widget.CheckBox logging=new android.widget.CheckBox(this);
        logging.setText("Ghi log cuộc gọi thử vào Download/ZaloWatch");
        logging.setChecked(debug);
        logging.setOnCheckedChangeListener((button,on)->debug=on);
        new AlertDialog.Builder(this).setTitle("Zalo Watch").setView(logging)
            .setMessage("Tạo cuộc gọi Telecom thử trong 45 giây? Không có âm thanh thoại. "
                    +"Hãy thử nghe hoặc từ chối trên đồng hồ.")
            .setNegativeButton("Hủy",(d,i)->finish())
            .setOnCancelListener(d->finish())
            .setPositiveButton("Bắt đầu",(d,i)->{
                if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0)
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
                else launch();
            }).show();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if(result.length>0 && result[0]==0) launch(); else fail("Cần thông báo để điều khiển cuộc gọi thử.");
    }
    private void launch() {
        Trace.init(this,debug);
        Trace.log("Simulator started user="+android.os.Process.myUserHandle());
        try {
            TelecomManager tm=getSystemService(TelecomManager.class);
            PhoneAccountHandle h=new PhoneAccountHandle(new ComponentName(this,TestService.class),"WatchTest");
            tm.registerPhoneAccount(PhoneAccount.builder(h,"Zalo Watch")
                .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED).build());
            if(!tm.isIncomingCallPermitted(h)||TestService.current!=null) {
                fail("Telecom chưa cho phép cuộc gọi thử."); return;
            }
            Trace.log("Test registered, requesting incoming call");
            try {
                startService(new Intent(this,TrialUi.class));
            } catch(RuntimeException e) { TrialUi.report("Start phoneCall service",e); }
            tm.addNewIncomingCall(h,new Bundle());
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
