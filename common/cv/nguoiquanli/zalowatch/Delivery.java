package cv.nguoiquanli.zalowatch;

import java.io.*;
import java.util.UUID;

/** Shared, bounded wire format. No phone number, audio, contact ID or history. */
public final class Delivery {
    public static final String[] LABELS={"incoming","active","background"};
    public static final String PATH="/zw/v1/name", ACK="/zw/v1/ack", CAPABILITY="zw_caller_v1";
    public static final int POSTED=10, BLOCKED=11, OFFLINE=12, TIMEOUT=13, STALE=14, CLEARED=15, MULTIPLE=16, RECEIVED=17;
    public static final long MAX_AGE=6500, TTL=10500;
    public final String id,name;
    public final long sequence,issued;
    public final boolean demo;
    public Delivery(String id,long sequence,long issued,String name,boolean demo) {
        this.id=UUID.fromString(id).toString();
        this.sequence=sequence;
        this.issued=issued;
        this.name=name==null?"":name.strip().replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]","");
        this.demo=demo;
        if(this.name.length()>256 || sequence<0) throw new IllegalArgumentException();
    }
    public byte[] encode() throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeUTF(id);
        out.writeLong(sequence);
        out.writeLong(issued);
        out.writeBoolean(demo);
        out.writeUTF(name);
        return bytes.toByteArray();
    }
    public static Delivery decode(byte[] data) throws IOException {
        if(data.length>1024) throw new IOException();
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
        String id=in.readUTF();
        long seq=in.readLong(),when=in.readLong();
        boolean demo=in.readBoolean();
        Delivery msg=new Delivery(id,seq,when,in.readUTF(),demo);
        if(in.available()!=0) throw new IOException();
        return msg;
    }
    public String token() { return id+"/"+sequence; }
    public boolean fresh(long now) { return issued>=now-MAX_AGE && issued<=now+MAX_AGE; }
    public boolean newerThan(long time,long seq) {
        return issued>time || (issued==time && sequence>seq);
    }
}
