import cv.nguoiquanli.zalowatch.Delivery;
import java.io.IOException;
import java.util.*;

public class DeliveryTest {
    static void check(boolean b) { if(!b) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        String id=UUID.randomUUID().toString();
        long now=System.currentTimeMillis();
        Delivery ring=new Delivery(id,30,now,"  Minh Anh · Thử ZW 😃\n",true);
        Delivery copy=Delivery.decode(ring.encode());
        check(copy.demo && copy.id.equals(id) && copy.name.equals("Minh Anh · Thử ZW 😃"));
        check(copy.token().equals(ring.token()));
        check(copy.fresh(now) && !copy.fresh(now+7000) && !copy.fresh(now-7000));
        Delivery end=Delivery.decode(new Delivery(id,31,now,null,true).encode());
        check(end.name.isEmpty() && end.newerThan(copy.issued,copy.sequence));
        check(!copy.newerThan(end.issued,end.sequence));
        check(!end.newerThan(end.issued,end.sequence));
        check(!copy.token().equals(end.token()));
        check(Set.of(Delivery.LABELS).equals(Set.of("incoming","active","background")));
        for(byte[] bad:new byte[][]{new byte[0],new byte[1100],Arrays.copyOf(ring.encode(),12)}) {
            try { Delivery.decode(bad); throw new AssertionError(); }
            catch(IOException expected) {}
        }
        System.out.println("Delivery checks passed");
    }
}
