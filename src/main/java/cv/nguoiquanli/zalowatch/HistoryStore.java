package cv.nguoiquanli.zalowatch;

import android.content.*;
import java.util.*;

/** Only Zalo stores the mapping. Timestamps are used for expiry, never for selecting a caller. */
final class HistoryStore {
    private final SharedPreferences prefs;
    HistoryStore(Context c) { prefs=c.getSharedPreferences("cv.zalowatch.recents",Context.MODE_PRIVATE); }

    synchronized boolean put(String alias,String account,String peer) {
        if(alias==null || !alias.equals(HistoryKey.alias(alias,false)) || prefs.contains(alias)) return false;
        long now=System.currentTimeMillis();
        String value=now+"/"+account+"/"+peer;
        if(!peer.equals(HistoryKey.peer(value,account,now))) return false;
        SharedPreferences.Editor edit=prefs.edit();
        ArrayList<String> keep=new ArrayList<>();
        for(var entry:prefs.getAll().entrySet()) {
            String key=entry.getKey();
            if(!key.equals(HistoryKey.alias(key,false)) || !(entry.getValue() instanceof String old)
                    || HistoryKey.peer(old,account,now)==null) edit.remove(key);
            else keep.add(key);
        }
        keep.sort(Comparator.comparingLong(k->Long.parseLong(prefs.getString(k,"").split("/")[0])));
        for(int i=0;i<=keep.size()-HistoryKey.LIMIT;i++) edit.remove(keep.get(i));
        edit.putString(alias,value).apply();
        return true;
    }

    String peer(String key,String login) {
        if(key==null || !key.equals(HistoryKey.alias(key,false))) return null;
        return HistoryKey.peer(prefs.getString(key,null),login,System.currentTimeMillis());
    }
}
