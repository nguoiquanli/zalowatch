package cv.nguoiquanli.zalowatch;

/** A callback always refers to one recorded incoming call, never to a recent number. */
final class HistoryKey {
    static final String ACCOUNT="ZaloCallAccount";
    static final String SERVICE="com.zing.zalo.comm.telecom.data.connection.CallConnectionService";
    static final long AGE=30L*86400000;
    static boolean owner(String value) {
        return ("com.zing.zalo/"+SERVICE).equals(value)
                || "com.zing.zalo/.comm.telecom.data.connection.CallConnectionService".equals(value);
    }
    // ListActionHelperCommon also handles SMS, contact edits and block-list operations.
    static boolean voiceAction(int tag) { return (tag>=10 && tag<=16) || tag==99; }
    static boolean incoming(int type) { return type==1 || type==3 || type==5; }
    static boolean timely(long date,long now) {
        return date>0 && now>=date && now-date<=AGE;
    }
    static String alias(String id) {
        if(id==null || !id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) return null;
        StringBuilder s=new StringBuilder("zw");
        for(char c:id.toCharArray()) if(c!='-') s.append((char)('a'+Character.digit(c,16)));
        return s+"@zalo.invalid";
    }
    static boolean isAlias(String address) {
        return address!=null && address.matches("zw[a-p]{32}@zalo[.]invalid");
    }
    static boolean validBinding(String value,String login,String alias) {
        if(value==null || login==null || login.isBlank()) return false;
        String[] p=value.split("/",-1);
        return p.length==3 && p[0].equals(login) && p[1].matches("[1-9][0-9]{0,18}")
                && !p[1].equals(login) && isAlias(p[2]) && (alias==null || alias.equals(p[2]));
    }
}
