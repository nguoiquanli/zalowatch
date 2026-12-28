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
        check(Identity.label("")==null && Identity.label(null)==null);
        check("An".equals(Identity.label("An")));
        check("Zalo".equals(Identity.APP));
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
            String watch=WatchAddress.encode(alias);
            check(watch.matches("[*]{3}[0-9]{25}[*]{3}"));
            check(WatchAddress.marked(watch) && WatchAddress.marked("tel:"+watch));
            check(alias.equals(WatchAddress.decode(watch)));
            check(alias.equals(WatchAddress.resolve("tel:"+watch)));
            check(alias.equals(WatchAddress.resolve("sip:"+alias)));
            check(WatchAddress.resolve(watch.replace("*",""))==null);
            check(WatchAddress.resolve(watch.substring(0,watch.length()-1))==null);
            check(alias.matches("zv[abcdefghijklmors]{20}@z[.]invalid"));
            check(!alias.matches(".*[0-9+*#,;pPwW].*"));
            check(alias.equals(HistoryKey.alias(alias,false)));
            check(alias.equals(HistoryKey.alias("sip:"+alias.replace("@","%40"),false)));
            check(alias.equals(HistoryKey.alias("tel:"+alias.toUpperCase(java.util.Locale.ROOT),true)));
        }
        for(String edge:new String[]{"a","s"}) {
            String test="zv"+edge.repeat(20)+HistoryKey.DOMAIN;
            check(test.equals(WatchAddress.resolve(WatchAddress.encode(test))));
        }
        String frame=WatchAddress.encode(a);
        check(!frame.equals(WatchAddress.encode(b)));
        check(frame.equals(WatchAddress.encode("sip:"+a.replace("@","%40"))));
        check(WatchAddress.marked(frame.substring(0,29)));
        check(WatchAddress.marked(frame.substring(1)));
        check(WatchAddress.resolve(frame.substring(1))==null);
        check(!WatchAddress.marked(frame.substring(3,28)));
        check(!WatchAddress.marked("***other-custom-address"));
        check(WatchAddress.resolve(frame.substring(3,28))==null);
        check(WatchAddress.resolve("***"+"9".repeat(25)+"***")==null);
        check(WatchAddress.resolve(frame+",12")==null && WatchAddress.resolve("sip:"+frame)==null);
        check(WatchAddress.encode(local)==null);
        for(String number:new String[]{null,"","112","*123#","*#06#","**21*0900000000#",
                "tel:0912345678","+84912345678","0".repeat(25),"sip:an@example.org"}) {
            check(!WatchAddress.marked(number));
            check(WatchAddress.resolve(number)==null && WatchAddress.encode(number)==null);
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
        check(HistoryKey.containsReference("sip:"+a));
        check(HistoryKey.containsReference("\u200e"+local+"\u200e"));
        check(!HistoryKey.containsReference("An"));
        check("An".equals(HistoryKey.display("An","Chi")));
        check("Chi".equals(HistoryKey.display("sip:"+a,"Chi")));
        check("Cuộc gọi Zalo".equals(HistoryKey.display(null,local)));
        for(String type:new String[]{"1","3","5"}) {
            check("An".equals(HistoryKey.syncLabel(a,type,"1","An",null)));
        }
        check(HistoryKey.syncLabel(a,"2","1","An",null)==null);
        check(HistoryKey.syncLabel(a,"1","2","An",null)==null);
        check(HistoryKey.syncLabel(local,"1","1","An",null)==null);
        check(HistoryKey.syncLabel("0912345678","1","1","An",null)==null);
        for(int action:new int[]{1,2,3}) {
            check(HistoryKey.detail(action,service,a,"sip:"+a,1,1,1)==HistoryKey.Action.CALLBACK);
            check(HistoryKey.detail(action,service,a,b,1,1,1)==HistoryKey.Action.STOP);
            check(HistoryKey.detail(action,service,a,a,1,1,2)==HistoryKey.Action.STOP);
            check(HistoryKey.detail(action,service,a,"0912345678",1,1,1)==HistoryKey.Action.STOP);
            check(HistoryKey.detail(action,sim,"0912345678","0912345678",1,1,1)==HistoryKey.Action.PASS);
            check(HistoryKey.detail(action,null,null,a,0,0,0)==HistoryKey.Action.STOP);
        }
        check(HistoryKey.detail(4,service,a,a,1,1,1)==HistoryKey.Action.PASS);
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
