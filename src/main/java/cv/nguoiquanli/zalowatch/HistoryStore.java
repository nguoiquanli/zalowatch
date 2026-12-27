package cv.nguoiquanli.zalowatch;

import android.content.*;
import java.util.*;

/** Per-host private storage. Zalo keeps the peer, Manager keeps only a random reference. */
final class HistoryStore {
    private final SharedPreferences prefs;
    private static final String CONFLICT="!";
    HistoryStore(Context c) { prefs=c.getSharedPreferences("cv.zalowatch.recents",Context.MODE_PRIVATE); }

    synchronized void put(long date,String value) {
        long now=System.currentTimeMillis();
        if(!HistoryKey.timely(date,now)) return;
        String key=Long.toString(date);
        String old=prefs.getString(key,null);
        if(value.equals(old)) return;
        SharedPreferences.Editor edit=prefs.edit();
        TreeSet<Long> keys=new TreeSet<>();
        for(String k:prefs.getAll().keySet()) {
            try {
                long d=Long.parseLong(k);
                if(HistoryKey.timely(d,now)) keys.add(d); else edit.remove(k);
            } catch(NumberFormatException ignored) { edit.remove(k); }
        }
        keys.add(date);
        edit.putString(key,old==null?value:CONFLICT);
        while(keys.size()>64) edit.remove(Long.toString(keys.pollFirst()));
        edit.apply();
    }

    String get(long date) {
        return HistoryKey.timely(date,System.currentTimeMillis())?prefs.getString(Long.toString(date),null):null;
    }
    long find(String alias) {
        if(!HistoryKey.isAlias(alias)) return 0;
        long match=0;
        for(var e:prefs.getAll().entrySet()) {
            if(!alias.equals(e.getValue())) continue;
            if(match!=0) return 0;
            try { match=Long.parseLong(e.getKey()); } catch(NumberFormatException err) { return 0; }
        }
        return match;
    }
}
