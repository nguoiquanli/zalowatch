package cv.nguoiquanli.zalowatch;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/** A reference to one incoming Zalo session. No phone, UID or caller name in the address. */
final class HistoryKey {
    static final String ACCOUNT="ZaloCallAccount";
    static final String SERVICE="com.zing.zalo.comm.telecom.data.connection.CallConnectionService";
    static final long AGE=30L*86400000;
    static final int LIMIT=64;
    // HFP converts P/W to pause/wait. Avoid digits, dial modifiers and the wildcard N.
    private static final String ALPHABET="abcdefghijklmors";
    private static final String DOMAIN="@z.invalid";
    private static final Pattern LOCAL=Pattern.compile("zv["+ALPHABET+"]{20}");
    private static final SecureRandom RANDOM=new SecureRandom();

    static String create() {
        StringBuilder key=new StringBuilder("zv");
        for(int i=0;i<20;i++) key.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return key.append(DOMAIN).toString();
    }

    private static String address(String raw) {
        if(raw==null || raw.length()>96) return "";
        String s=raw.toLowerCase(Locale.ROOT);
        if(s.startsWith("sip:") || s.startsWith("tel:")) s=s.substring(4);
        return s.replace("%40","@");
    }

    // Accept only the entire random key. Some hands-free transports return just the SIP user.
    static String alias(String raw,boolean handsFree) {
        String s=address(raw);
        if(s.endsWith(DOMAIN)) s=s.substring(0,s.length()-DOMAIN.length());
        else if(!handsFree) return null;
        return LOCAL.matcher(s).matches()?s+DOMAIN:null;
    }

    static boolean marked(String raw) {
        String s=address(raw);
        return s.startsWith("zv") && (s.endsWith(DOMAIN) || LOCAL.matcher(s).matches())
                || s.startsWith("zw") && s.endsWith("@zalo.invalid");
    }

    static boolean owner(String value) {
        return ("com.zing.zalo/"+SERVICE).equals(value)
                || "com.zing.zalo/.comm.telecom.data.connection.CallConnectionService".equals(value);
    }
    static boolean voiceAction(int tag) { return (tag>=10 && tag<=16) || tag==99; }
    static boolean incoming(int type) { return type==1 || type==3 || type==5; }
    static boolean timely(long date,long now) {
        return date>0 && now>=date && now-date<=AGE;
    }

    enum Action { PASS, STOP, CALLBACK }
    static Action selected(int tag,String component,String raw,String selected,long id,int type) {
        if(!voiceAction(tag)) return Action.PASS;
        if(!owner(component) && !marked(raw) && !marked(selected)) return Action.PASS;
        String key=alias(raw,false);
        if(key==null || !key.equals(alias(selected,false)) || id<=0 || !incoming(type)) return Action.STOP;
        return Action.CALLBACK;
    }

    // Samsung may wrap the address in bidi markers or display only its SIP user.
    static boolean containsReference(String value) {
        return value!=null && LOCAL.matcher(value.toLowerCase(Locale.ROOT)).find();
    }

    static String display(String cnap,String cached) {
        for(String s:new String[]{cnap,cached}) {
            if(Identity.label(s)==null || containsReference(s) || marked(s)) continue;
            return s;
        }
        return "Cuộc gọi Zalo";
    }

    static Action detail(int action,String component,String raw,String choice,long id,int type,int presentation) {
        if(action<1 || action>3) return Action.PASS;
        Action result=selected(11,component,raw,choice,id,type);
        return result==Action.CALLBACK && presentation!=1?Action.STOP:result;
    }

    static String syncLabel(String raw,String type,String presentation,String cnap,String cached) {
        if(!"1".equals(presentation) || !("1".equals(type) || "3".equals(type) || "5".equals(type))
                || alias(raw,false)==null) return null;
        return display(cnap,cached);
    }

    static String peer(String binding,String owner,long now) {
        if(binding==null || owner==null || owner.isBlank()) return null;
        String[] parts=binding.split("/",-1);
        if(parts.length!=3 || !owner.equals(parts[1]) || owner.equals(parts[2])
                || !parts[2].matches("[1-9][0-9]{0,18}")) return null;
        try { return timely(Long.parseLong(parts[0]),now)?parts[2]:null; }
        catch(NumberFormatException e) { return null; }
    }
}
