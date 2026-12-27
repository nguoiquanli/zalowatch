package cv.nguoiquanli.zalowatch;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Reads standard APK DEX code items. No host classes are initialized during discovery. */
final class Discovery {
    private static final String[] MARKS = {
        "telecom registration already failed (", "onIncomingCall isInNativeCall returned!",
        "onAnswer from telecom - opening the call screen to accept", "ZaloCallAccount",
        "Zalo:Call", "updateCalleeZaloInfo: set peerZaloId = ",
        "\"uid\":", "\"phone\":", "\"dpn\":", "sourceType", "contactProfile", "callType", "subType"
    };
    private static final int CONNECTION=4, REPO=8, REQUEST=16, UPDATE=32, UID=64,
            PHONE=128, NAME=256, LOCAL=8192, CALLBACK=512|1024|2048|4096, PROFILE=UID|PHONE|NAME;
    private final Map<String,Set<String>> hits = new HashMap<>();
    private final Set<String> audio = new HashSet<>(), incoming = new HashSet<>();
    private byte[] data;
    private int strings, types, protos, methods, fields, resource, pos;
    private int u16(int p) { return (data[p]&255) | ((data[p+1]&255)<<8); }
    private int i32(int p) { return u16(p) | u16(p+2)<<16; }
    private int leb() {
        int n=0;
        for (int s=0;s<35;s+=7) {
            int b=data[pos++]&255;
            n|=(b&127)<<s;
            if (b<128) return n;
        }
        throw new IllegalArgumentException("Invalid DEX offset");
    }
    private String str(int index) {
        int p=i32(strings+4*index);
        while (data[p++]<0) {}
        int end=p;
        while(data[end]!=0) end++;
        return new String(data,p,end-p,java.nio.charset.StandardCharsets.UTF_8);
    }
    private int lookup(String s) {
        int lo=0,hi=i32(56)-1;
        while(lo<=hi) {
            int mid=(lo+hi)>>>1;
            int c=str(mid).compareTo(s);
            if(c==0) return mid;
            if(c<0) lo=mid+1; else hi=mid-1;
        }
        return -1;
    }
    private String type(int n) { return str(i32(types+4*n)); }
    private String owner(int m) {
        String t=type(u16(methods+8*m));
        return t.substring(1,t.length()-1).replace('/','.');
    }
    private String key(int m) { return owner(m)+"#"+str(i32(methods+8*m+4)); }
    private static int width(int op) {
        if(op==24) return 5;
        if(op==250||op==251) return 4;
        if(op>=110&&op<=120) return 3;
        return switch(op) {
            case 3,6,9,20,23,27,36,37,38,42,43,44,252,253 -> 3;
            case 2,5,8,19,21,22,25,26,28,31,32,34,35,41,254,255 -> 2;
            default -> (op>=45&&op<=61 || op>=68&&op<=109 || op>=144&&op<=175 || op>=208&&op<=226)?2:1;
        };
    }
    private void add(String kind,String value) {
        hits.computeIfAbsent(kind,k->new HashSet<>()).add(value);
    }
    private String field(int index) {
        int p=fields+8*index;
        String host=type(u16(p));
        return host.substring(1,host.length()-1).replace('/','.')+"#"+str(i32(p+4));
    }
    private boolean signature(int index,String result,String... args) {
        int proto=protos+12*u16(methods+8*index+2), list=i32(proto+8);
        if(!type(i32(proto+4)).endsWith(result) || list==0 || i32(list)!=args.length) return false;
        for(int i=0;i<args.length;i++) if(!type(u16(list+4+2*i)).equals(args[i])) return false;
        return true;
    }
    // Optional call identity hints. Discover wire fields from their JSON keys,
    // never infer them from the order of members in an obfuscated class.
    private void identity(int m,int start,int end,int flags,int[] mask) {
        boolean json=(flags&PROFILE)==PROFILE && owner(m).endsWith(".ContactProfile");
        int mark=0;
        for(int p=start;p<end;) {
            int op=data[p]&255;
            if(op==0 && data[p+1]!=0) break;
            if(json && (op==26 || op==27)) mark=mask[op==26?u16(p+2):i32(p+2)];
            if(json && op==0x54 && mark!=0) {
                int f=u16(p+2);
                if(type(u16(fields+8*f+2)).equals("Ljava/lang/String;")) {
                    if(mark==UID) add("uid",field(f));
                    if(mark==PHONE) add("phone",field(f));
                    if(mark==NAME) add("display",field(f));
                }
                mark=0;
            }
            if((flags&REQUEST)!=0 && (op==0x70 || op==0x76)) {
                int ctor=u16(p+2);
                if(key(ctor).endsWith("#<init>") && signature(ctor,"V","Ljava/lang/String;",
                        "Ljava/lang/String;","Landroid/net/Uri;","Z","Z")) add("request",owner(ctor));
            }
            if((flags&UPDATE)!=0 && op>=0x52 && op<=0x5f) {
                int f=u16(p+2);
                if(op==0x54 && type(u16(fields+8*f+2)).endsWith("/ContactProfile;")
                        && field(f).startsWith(owner(m)+"#")) add("profile",field(f));
                if(op==0x5a) add("peer",field(f));
                if(op==0x59) add("callId",field(f));
                add("update",key(m));
            }
            if((flags&LOCAL)!=0 && (op==0x71 || op==0x77)) {
                int target=u16(p+2);
                if(signature(target,"/ContactProfile;","Ljava/lang/String;","Z")) add("local",key(target));
            }
            p+=2*width(op);
        }
    }
    private void inspect(int method,int code,int[] mask) {
        int start=code+16,end=start+2*i32(code+12), flags=0;
        for(int p=start;p<end;) {
            int op=data[p]&255;
            if(op==0 && data[p+1]!=0) break;
            if(op==0x60 && resource>=0 && i32(fields+8*u16(p+2)+4)==resource) flags|=LOCAL;
            if(op==26||op==27) flags|=mask[op==26?u16(p+2):i32(p+2)];
            p+=2*width(op);
        }
        if(flags==0) return;
        if((flags&(REQUEST|UPDATE|LOCAL))!=0 || (flags&PROFILE)==PROFILE) identity(method,start,end,flags,mask);
        if((flags&CALLBACK)==CALLBACK && owner(method).equals("com.zing.zalo.ui.IntentHandlerActivity")
                && signature(method,"V","Landroid/content/Intent;")) {
            for(int p=start;p<end;) {
                int op=data[p]&255;
                if(op==0 && data[p+1]!=0) break;
                if(op==0x62) {
                    int f=u16(p+2);
                    if(type(u16(fields+8*f)).equals("Lcom/zing/zalocore/CoreUtility;")
                            && type(u16(fields+8*f+2)).equals("Ljava/lang/String;")) {
                        add("login",field(f));
                        add("callback",key(method));
                    }
                }
                p+=2*width(op);
            }
        }
        if((flags&CONNECTION)!=0) add("connection",owner(method));
        if((flags&REPO)!=0) add("repo",owner(method));
        if((flags&3)==0) return;
        for(int p=start;p<end;) {
            int op=data[p]&255;
            if(op==0 && data[p+1]!=0) break;
            if(op==113||op==119) {
                int m=u16(p+2), proto=protos+12*u16(methods+8*m+2);
                if(i32(proto+8)==0 && type(i32(proto+4)).equals("Z")) {
                    if((flags&1)!=0) audio.add(key(m));
                    if((flags&2)!=0) incoming.add(key(m));
                }
            }
            p+=2*width(op);
        }
    }
    private void dex(byte[] bytes) {
        data=bytes;
        strings=i32(60); types=i32(68); protos=i32(76); methods=i32(92);
        int[] mask=new int[i32(56)];
        fields=i32(84);
        resource=lookup("str_call_other_hangup_toast");
        boolean relevant=resource>=0;
        for(int i=0;i<MARKS.length;i++) {
            int id=lookup(MARKS[i]);
            if(id>=0) { mask[id]=1<<i; relevant=true; }
        }
        if(!relevant) return;
        for(int i=0;i<i32(96);i++) {
            pos=i32(i32(100)+32*i+24);
            if(pos==0) continue;
            int fields=leb()+leb(), direct=leb(), virtual=leb();
            for(int k=0;k<fields;k++) {leb();leb();}
            for(int k=0,m=0;k<direct+virtual;k++) {
                if(k==direct) m=0;
                m+=leb();leb();
                int code=leb();
                if(code!=0) inspect(m,code,mask);
            }
        }
    }
    static Properties scan(String apk) throws IOException {
        Discovery d=new Discovery();
        try(ZipFile zip=new ZipFile(apk)) {
            var entries=zip.entries();
            while(entries.hasMoreElements()) {
                var e=entries.nextElement();
                if(!e.getName().matches("classes[0-9]*[.]dex")) continue;
                try(InputStream in=zip.getInputStream(e)) {
                    d.dex(in.readAllBytes());
                    d.data=null;
                }
            }
        }
        d.audio.retainAll(d.incoming);
        if(d.hits.containsKey("connection") && d.hits.containsKey("repo"))
            d.hits.put("gate",d.audio);
        Properties result=new Properties();
        d.hits.forEach((k,v)->{if(v.size()==1) result.setProperty(k,v.iterator().next());});
        return result;
    }
    public static void main(String[] args) throws IOException {
        for(String apk:args) System.out.println(apk+" "+scan(apk));
    }
}
