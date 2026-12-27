package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class WatchActivity extends Activity {
    private TextView label;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable update=new Runnable() {
        public void run() {
            NotificationManager nm=NameService.channel(WatchActivity.this);
            String text=nm.areNotificationsEnabled() && nm.getNotificationChannel(NameService.CHANNEL).getImportance()!=0
                ?"Đã sẵn sàng\n\nBật Wear OS trong Zalo Watch trên điện thoại."
                :"Cần cấp quyền thông báo cho Zalo Watch.";
            for(var item:nm.getActiveNotifications()) if(item.getId()==NameService.ID) {
                Bundle b=item.getNotification().extras;
                text=b.getString(Notification.EXTRA_TITLE)+"\n\n"+b.getString(Notification.EXTRA_TEXT);
            }
            label.setText(text);
            timer.postDelayed(this,1000);
        }
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        label=new TextView(this);
        label.setGravity(Gravity.CENTER);
        int pad=getResources().getDisplayMetrics().widthPixels/7;
        label.setPadding(pad,pad/2,pad,pad/2);
        label.setTextSize(16);
        label.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        setContentView(label);
        if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
    }
    @Override protected void onResume() { super.onResume(); update.run(); }
    @Override protected void onPause() { timer.removeCallbacks(update); super.onPause(); }
}
