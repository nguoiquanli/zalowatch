package cv.nguoiquanli.zalowatch;

import java.math.BigInteger;
import java.util.regex.Pattern;

/**
 * Watch Telecom treats an address containing @ as SIP. The companion account
 * carries tel handles, and HFP strips letters. Preserve all 80 random bits in
 * a star-framed reference. No phone number, '+' prefix, '#' or post-dial part.
 * Never accept digits alone or look up the most recent session.
 */
final class WatchAddress {
    private static final String FRAME="***";
    private static final int WIDTH=25;
    private static final Pattern EXACT=Pattern.compile("[*]{3}[0-9]{25}[*]{3}");

    private static final Pattern DAMAGED=Pattern.compile(
            "(?:[*]{3}[0-9]{16,25}[*]{0,3}|[*]{0,3}[0-9]{16,25}[*]{3})");

    static String encode(String raw) {
        String key=HistoryKey.alias(raw,false);
        if(key==null) return null;
        BigInteger value=BigInteger.ZERO;
        for(int i=2;i<22;i++) {
            int digit=HistoryKey.ALPHABET.indexOf(key.charAt(i));
            if(digit<0) return null;
            value=value.shiftLeft(4).add(BigInteger.valueOf(digit));
        }
        String digits=value.toString();
        return FRAME+"0".repeat(WIDTH-digits.length())+digits+FRAME;
    }

    private static String body(String raw) {
        if(raw==null || raw.length()>96) return "";
        return raw.regionMatches(true,0,"tel:",0,4)?raw.substring(4):raw;
    }

    static boolean marked(String raw) {
        if(HistoryKey.marked(raw)) return true;
        String s=body(raw);
        // Stop damaged references rather than attempt a cellular call. Do not
        // capture normal numbers, short codes or carrier commands ending in #.
        return DAMAGED.matcher(s).matches();
    }

    static String decode(String raw) {
        String s=body(raw);
        if(!EXACT.matcher(s).matches()) return null;
        BigInteger value=new BigInteger(s.substring(FRAME.length(),FRAME.length()+WIDTH));
        if(value.bitLength()>80) return null;
        StringBuilder key=new StringBuilder("zv");
        for(int i=19;i>=0;i--)
            key.append(HistoryKey.ALPHABET.charAt(value.shiftRight(4*i).intValue()&15));
        return key.append(HistoryKey.DOMAIN).toString();
    }

    static String resolve(String raw) {
        String key=decode(raw);
        return key!=null?key:HistoryKey.alias(raw,true);
    }
}
