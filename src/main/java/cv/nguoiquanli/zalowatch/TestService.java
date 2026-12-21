package cv.nguoiquanli.zalowatch;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.telecom.*;
import android.widget.Toast;
import java.util.List;

public class TestService extends ConnectionService {
    static volatile Trial current;
    static final String NAME="Zalo Watch · Cuộc gọi thử";
    @Override public Connection onCreateIncomingConnection(PhoneAccountHandle h,ConnectionRequest req) {
        if(current!=null) return Connection.createFailedConnection(new DisconnectCause(DisconnectCause.BUSY));
        Trial call=new Trial();
        current=call;
        call.setConnectionProperties(Connection.PROPERTY_SELF_MANAGED);
        call.setAudioModeIsVoip(true);
        call.setAddress(Uri.parse("sip:test@zalowatch.invalid"),TelecomManager.PRESENTATION_ALLOWED);
        call.setCallerDisplayName(NAME,TelecomManager.PRESENTATION_ALLOWED);
        call.setRinging();
        Trace.log("Test RINGING");
        new Handler(getMainLooper()).postDelayed(()->call.end(DisconnectCause.LOCAL,"timeout"),45000);
        return call;
    }
    @Override public void onCreateIncomingConnectionFailed(PhoneAccountHandle h,ConnectionRequest r) {
        Trace.log("Test creation failed");
        if(current==null) TrialUi.close(this);
        Toast.makeText(this,"Telecom từ chối tạo cuộc gọi",Toast.LENGTH_LONG).show();
    }
    public static class Control extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i) {
            Trial t=current;
            if(t==null || i.getLongExtra("id",0)!=t.id) return;
            Trace.log("Notification action "+i.getAction());
            if("answer".equals(i.getAction())) t.onAnswer();
            else if("reject".equals(i.getAction())) t.onReject();
            else t.onDisconnect();
        }
    }
    final class Trial extends Connection {
        final long id=System.nanoTime();
        PendingIntent action(String key) {
            Intent i=new Intent(TestService.this,Control.class).setAction(key).putExtra("id",id);
            return PendingIntent.getBroadcast(TestService.this,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        }
        @Override public void onShowIncomingCallUi() { if(current==this) TrialUi.show(TestService.this,this); }
        @Override public void onAnswer() {
            if(current!=this||getState()!=STATE_RINGING) return;
            setActive(); Trace.log("Test ACTIVE"); TrialUi.show(TestService.this,this);
        }
        @Override public void onAnswer(int video) { onAnswer(); }
        @Override public void onDisconnect() { end(DisconnectCause.LOCAL,"disconnect"); }
        @Override public void onReject() { end(DisconnectCause.REJECTED,"reject"); }
        @Override public void onReject(int reason) { onReject(); }
        @Override public void onReject(String msg) { onReject(); }
        @Override public void onAbort() { end(DisconnectCause.CANCELED,"abort"); }
        @Override public void onCallEndpointChanged(CallEndpoint ep) { Trace.log("Test endpoint="+ep.getEndpointType()); }
        @Override public void onAvailableCallEndpointsChanged(List<CallEndpoint> list) {
            for(CallEndpoint ep:list) Trace.log("Test available="+ep.getEndpointType());
        }
        void end(int cause,String why) {
            if(current!=this) return;
            current=null;
            Trace.log("Test ended "+why);
            setDisconnected(new DisconnectCause(cause));
            destroy();
            TrialUi.close(TestService.this);
        }
    }
}
