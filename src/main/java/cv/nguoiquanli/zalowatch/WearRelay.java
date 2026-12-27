package cv.nguoiquanli.zalowatch;

import android.content.*;
import android.os.*;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Only loaded in the module's own process, never in Zalo or the Samsung plugin. */
public final class WearRelay extends BroadcastReceiver {
    private static final ExecutorService executor=Executors.newFixedThreadPool(2);
    @Override public void onReceive(Context c,Intent i) {
        if(!WatchLink.DIRECT.equals(i.getAction())) return;
        String pkg=getSentFromPackage();
        boolean demo=Entry.MODULE.equals(pkg);
        if(!demo && !Entry.HOST.equals(pkg)) return;
        long time=i.getLongExtra("time",-1);
        long age=SystemClock.elapsedRealtime()-time;
        if(age<0 || age>4000) return;
        ResultReceiver receipt=i.getParcelableExtra("receipt",ResultReceiver.class);
        if(receipt==null) return;
        Delivery msg;
        try {
            msg=new Delivery(i.getStringExtra("id"),time,i.getLongExtra("issued",0),
                    i.getStringExtra("name"),demo);
        } catch(RuntimeException invalid) { return; }
        PendingResult token=goAsync();
        Context app=c.getApplicationContext();
        executor.execute(()->{
            try {
                int code=transmit(app,msg);
                if(!msg.name.isEmpty()) receipt.send(code,null);
            } catch(Exception e) {
                if(!msg.name.isEmpty()) receipt.send(Delivery.TIMEOUT,null);
            } finally { token.finish(); }
        });
    }

    private static int transmit(Context c,Delivery msg) throws Exception {
        if(!msg.fresh(System.currentTimeMillis())) return Delivery.STALE;
        var capability=Tasks.await(Wearable.getCapabilityClient(c).getCapability(
                Delivery.CAPABILITY,CapabilityClient.FILTER_REACHABLE),1500,TimeUnit.MILLISECONDS);
        String target=null;
        for(Node n:capability.getNodes()) if(n.isNearby()) {
            if(target!=null) return Delivery.MULTIPLE;
            target=n.getId();
        }
        if(target==null) return Delivery.OFFLINE;
        final String node=target;
        MessageClient client=Wearable.getMessageClient(c);
        CountDownLatch wait=new CountDownLatch(1);
        AtomicInteger result=new AtomicInteger(Delivery.TIMEOUT);
        MessageClient.OnMessageReceivedListener listener=event->{
            if(!Delivery.ACK.equals(event.getPath()) || !node.equals(event.getSourceNodeId())) return;
            String answer=new String(event.getData(),StandardCharsets.UTF_8);
            String prefix=msg.token()+"/";
            if(!answer.startsWith(prefix)) return;
            try { result.set(Integer.parseInt(answer.substring(prefix.length()))); wait.countDown(); }
            catch(NumberFormatException ignored) {}
        };
        try {
            if(!msg.name.isEmpty()) Tasks.await(client.addListener(listener),1,TimeUnit.SECONDS);
            if(!msg.fresh(System.currentTimeMillis())) return Delivery.STALE;
            Tasks.await(client.sendMessage(node,Delivery.PATH,msg.encode()),1200,TimeUnit.MILLISECONDS);
            if(!msg.name.isEmpty()) wait.await(1800,TimeUnit.MILLISECONDS);
            return result.get();
        } finally { if(!msg.name.isEmpty()) client.removeListener(listener); }
    }
}
