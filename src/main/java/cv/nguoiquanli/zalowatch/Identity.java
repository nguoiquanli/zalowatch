package cv.nguoiquanli.zalowatch;

/** Require a fresh one-to-one incoming request for the exact Zalo peer. */
final class Identity {
    static boolean matches(int callId, long peer, String profileUser, String display, String request,
                           String name, long elapsed, boolean incoming, String uri) {
        if(!incoming || !"Zalo:Call".equals(uri) || callId==0 || peer<=0
                || !Long.toString(peer).equals(profileUser) || display==null || display.isBlank()
                || !display.equals(name) || "Group Call".equals(name) || request==null
                || elapsed<0 || elapsed>10000) return false;
        String prefix=callId+"-";
        return request.startsWith(prefix) && request.substring(prefix.length()).matches("[0-9]{1,19}");
    }

    static final String APP="Zalo";
    static String label(String name) {
        return name==null || name.isBlank()?null:name;
    }
}
