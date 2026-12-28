package cv.nguoiquanli.zalowatch;

public class IdentityTest {
    private static void check(boolean condition) {
        if(!condition) throw new AssertionError();
    }
    public static void main(String[] args) {
        check(Identity.matches(8,17,"17","An","8-10900","An",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"18","An","8-10900","An",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","8-10900","An",100,false,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","80-10900","An",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","8-10900","An",11000,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","An","8-10900","An",100,true,"tel:12345"));
        check(!Identity.matches(8,17,"17","An","8-10900","Chi",100,true,"Zalo:Call"));
        check(!Identity.matches(8,17,"17","Group Call","8-10900","Group Call",100,true,"Zalo:Call"));
        check(Identity.label("",true,true)==null);
        check("An".equals(Identity.label("An",true,true)));
        check("An".equals(Identity.label("An",false,false)));
        check("An · Zalo".equals(Identity.label("An",true,false)));
        String service="com.zing.zalo/"+HistoryKey.SERVICE;
        check(HistoryKey.owner(service));
        check(HistoryKey.owner("com.zing.zalo/.comm.telecom.data.connection.CallConnectionService"));
        check(!HistoryKey.owner("com.android.phone/com.android.services.telephony.TelephonyConnectionService"));
        check(!HistoryKey.owner(null) && !HistoryKey.owner(service+"2"));
        for(int tag:new int[]{10,11,12,13,14,15,16,99}) check(HistoryKey.voiceAction(tag));
        for(int tag:new int[]{0,9,17,20,30,40,50,72,81,92}) check(!HistoryKey.voiceAction(tag));
        check(HistoryKey.incoming(1) && HistoryKey.incoming(3) && HistoryKey.incoming(5));
        check(!HistoryKey.incoming(2) && !HistoryKey.incoming(4) && !HistoryKey.incoming(6));
        String a=HistoryKey.create(), b=HistoryKey.create();
        String local=a.substring(0,a.indexOf('@'));
        check(!a.equals(b) && a.length()<=32 && a.endsWith("@z.invalid"));
        for(int i=0;i<1000;i++) {
            String alias=HistoryKey.create();
            check(alias.matches("zv[abcdefghijklmors]{20}@z[.]invalid"));
            check(!alias.matches(".*[0-9+*#,;pPwW].*"));
            check(alias.equals(HistoryKey.alias(alias,false)));
            check(alias.equals(HistoryKey.alias("sip:"+alias.replace("@","%40"),false)));
            check(alias.equals(HistoryKey.alias("tel:"+alias.toUpperCase(java.util.Locale.ROOT),true)));
        }
        check(HistoryKey.alias(local,false)==null);
        check(a.equals(HistoryKey.alias(local,true)));
        for(String bad:new String[]{"",null,"tel:+84912345678","0912345678","112","Zalo:Call",
                "sip:alice@example.org",a+";123",a+",1",a.substring(1),local+"@other.invalid","zv@z.invalid"}) {
            check(HistoryKey.alias(bad,false)==null && HistoryKey.alias(bad,true)==null);
        }
        String sim="com.android.phone/com.android.services.telephony.TelephonyConnectionService";
        for(String number:new String[]{"0912345678","+84912345678","112","*123#","sip:an@example.org"}) {
            check(HistoryKey.selected(11,sim,number,number,1,1)==HistoryKey.Action.PASS);
            check(HistoryKey.selected(11,null,number,number,1,1)==HistoryKey.Action.PASS);
            check(HistoryKey.selected(11,service,number,number,1,1)==HistoryKey.Action.STOP);
        }
        check(HistoryKey.selected(11,service,a,a,3,1)==HistoryKey.Action.CALLBACK);
        check(HistoryKey.selected(10,null,a,a,3,3)==HistoryKey.Action.CALLBACK);
        check(HistoryKey.selected(11,sim,a,a,3,5)==HistoryKey.Action.CALLBACK);
        check(HistoryKey.selected(11,service,a,b,3,1)==HistoryKey.Action.STOP);
        check(HistoryKey.selected(11,service,a,"0912345678",3,1)==HistoryKey.Action.STOP);
        check(HistoryKey.selected(11,sim,a,a,3,2)==HistoryKey.Action.STOP);
        check(HistoryKey.selected(11,null,a,a,0,1)==HistoryKey.Action.STOP);
        check(HistoryKey.selected(72,service,a,a,3,1)==HistoryKey.Action.PASS);
        check(HistoryKey.selected(11,null,"zwold@zalo.invalid",null,3,1)==HistoryKey.Action.STOP);
        check("200".equals(HistoryKey.peer("1000/100/200","100",1020)));
        check(HistoryKey.peer("1000/100/200","300",1020)==null);
        check(HistoryKey.peer("1000/100/100","100",1020)==null);
        check(HistoryKey.peer("1000/100/200","100",999)==null);
        check(HistoryKey.peer("1000/100/200","100",HistoryKey.AGE+1001)==null);
        check(HistoryKey.peer("100/200/"+a,"100",1020)==null);
        check(HistoryKey.peer(null,"100",1000)==null);
        check(HistoryKey.timely(1,HistoryKey.AGE+1));
        check(!HistoryKey.timely(1,HistoryKey.AGE+2));
        check(!HistoryKey.timely(0,1) && !HistoryKey.timely(2,1));
        System.out.println("Identity checks passed");
    }
}
