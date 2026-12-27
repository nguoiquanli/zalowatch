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
        check(Identity.number("84912345678","84912345678")==null);
        for(String invalid:new String[]{"","******123","*123#","00000000","12345678","1;2345678","0901112222,1"})
            check(Identity.number(invalid,"17")==null);
        check("+12025550147".equals(Identity.number("+1 202-555-0147","17")));
        check("+84912345678".equals(Identity.number("84912345678","17")));
        check("0912345678".equals(Identity.number("0912 345 678","17")));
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
        String a=HistoryKey.alias("01234567-89ab-4cde-8123-456789abcdef");
        String b=HistoryKey.alias("abcdef01-89ab-4cde-8123-456789abcdef");
        check(HistoryKey.isAlias(a) && !a.equals(b) && !a.matches(".*[0-9].*"));
        check(!HistoryKey.isAlias("+84912345678") && !HistoryKey.isAlias(null));
        check(!HistoryKey.isAlias(a.substring(1)) && !HistoryKey.isAlias(a+"X"));
        String first="100/200/"+a;
        check(HistoryKey.validBinding(first,"100",null));
        check(HistoryKey.validBinding(first,"100",a));
        check(!HistoryKey.validBinding(first,"100",b));
        check(!HistoryKey.validBinding(first,"300",a));
        check(!HistoryKey.validBinding("100/100/"+a,"100",a));
        check(!HistoryKey.validBinding("!","100",null));
        check(!HistoryKey.validBinding(null,"100",null));
        check(HistoryKey.timely(1,HistoryKey.AGE+1));
        check(!HistoryKey.timely(1,HistoryKey.AGE+2));
        check(!HistoryKey.timely(0,1) && !HistoryKey.timely(2,1));
        System.out.println("Identity checks passed");
    }
}
