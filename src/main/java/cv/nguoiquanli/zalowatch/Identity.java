package cv.nguoiquanli.zalowatch;

/** Do not treat account IDs, a matching display name or a simulator number as a real number. */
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

    static String number(String value,String profileUser) {
        if(value==null || value.length()>40) return null;
        String tel=value.replaceAll("[ ()-]","");
        if(!tel.matches("(?:[+][1-9][0-9]{6,14}|0[1-9][0-9]{7,10}|84[1-9][0-9]{8,9})")) return null;
        if(tel.replace("+","").equals(profileUser)) return null;
        return tel.startsWith("84")?"+"+tel:tel;
    }

    static String label(String name,boolean zalo,boolean phone) {
        if(name==null || name.isBlank()) return null;
        if(!zalo || phone || name.equalsIgnoreCase("Zalo") || name.endsWith(" · Zalo")) return name;
        return name+" · Zalo";
    }
}
