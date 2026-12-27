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
    static final String NAME="Minh Anh · Thử ZW";
    static final String NUMBER="+1 202-555-0147";
    static final Uri ADDRESS=Uri.parse("tel:+12025550147");
    @Override public Connection onCreateIncomingConnection(PhoneAccountHandle h,ConnectionRequest req) {
        if(!TrialUi.expecting || current!=null) return Connection.createFailedConnection(new DisconnectCause(DisconnectCause.BUSY));
        TrialUi.expecting=false;
        Trial call=new Trial();
        current=call;
        call.setConnectionProperties(Connection.PROPERTY_SELF_MANAGED);
        call.setAudioModeIsVoip(true);
        if(call.identity!=null) call.setAddress(call.identity,TelecomManager.PRESENTATION_ALLOWED);
        call.setCallerDisplayName(NAME,TelecomManager.PRESENTATION_ALLOWED);
        if(call.probe) {
            call.setStatusHints(new StatusHints("ZW Status",android.graphics.drawable.Icon.createWithResource(
                this,android.R.drawable.sym_action_call),null));
            Bundle extras=new Bundle();
            extras.putString(Connection.EXTRA_CALL_SUBJECT,"ZW Subject");
            call.putExtras(extras);
        }
        call.setRinging();
        WatchLink.observe(this,call);
        Trace.log("Test RINGING name="+NAME+" addressScheme="+(call.identity==null?"none":call.identity.getScheme())+" notificationAvatar=MA");
        new Handler(getMainLooper()).postDelayed(()->{ if(call.getState()==Connection.STATE_RINGING) call.end(DisconnectCause.LOCAL,"ring timeout"); },45000);
        return call;
    }
    @Override public void onCreateIncomingConnectionFailed(PhoneAccountHandle h,ConnectionRequest r) {
        Trace.log("Test creation failed");
        if(current==null) TrialUi.close(this);
        Toast.makeText(this,"Telecom từ chối tạo cuộc gọi",Toast.LENGTH_LONG).show();
    }
    @Override public void onDestroy() {
        if(current!=null) current.end(DisconnectCause.LOCAL,"service stopped");
        super.onDestroy();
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
        final boolean probe=TrialUi.probe();
        final Uri identity=TrialUi.address();
        final boolean record=TrialUi.withAudio();
        TrialAudio audio;
        final long id=System.nanoTime();
        PendingIntent action(String key) {
            Intent i=new Intent(TestService.this,Control.class).setAction(key).putExtra("id",id);
            return PendingIntent.getBroadcast(TestService.this,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        }
        @Override public void onShowIncomingCallUi() { if(current==this) TrialUi.show(TestService.this,this); }
        @Override public void onAnswer() {
            if(current!=this||getState()!=STATE_RINGING) return;
            setActive(); Trace.log("Test ACTIVE"); TrialUi.show(TestService.this,this);

            new Handler(getMainLooper()).postDelayed(()->end(DisconnectCause.LOCAL,"30s test complete"),30000);
            if(record) {
                audio=new TrialAudio(TestService.this);
                audio.start();
            }
        }
        @Override public void onAnswer(int video) { onAnswer(); }
        @Override public void onDisconnect() { end(DisconnectCause.LOCAL,"disconnect"); }
        @Override public void onReject() { end(DisconnectCause.REJECTED,"reject"); }
        @Override public void onReject(int reason) { onReject(); }
        @Override public void onReject(String msg) { onReject(); }
        @Override public void onAbort() { end(DisconnectCause.CANCELED,"abort"); }
        @Override public void onCallEndpointChanged(CallEndpoint ep) { Trace.log("Test endpoint="+ep.getEndpointType()+" "+ep.getEndpointName()); if(audio!=null) audio.routes(); }
        @Override public void onAvailableCallEndpointsChanged(List<CallEndpoint> list) {
            for(CallEndpoint ep:list) Trace.log("Test available="+ep.getEndpointType()+" "+ep.getEndpointName());
        }
        void end(int cause,String why) {
            if(current!=this) return;
            current=null;
            if(audio!=null) audio.close();
            Trace.log("Test ended "+why);
            setDisconnected(new DisconnectCause(cause));
            destroy();
            TrialUi.close(TestService.this);
        }
    }
}
