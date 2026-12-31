package rangecontrol;

import java.util.Arrays;
import net.minecraft.network.PacketBuffer;
import java.io.IOException;

final class Row {
    static final int MULTI=1, SINGLE=2, ME=3, CABLE=4, CHEST=5, DATA=6;
    // Six-bit face masks in ForgeDirection order. Peer indices refer to the sorted server list.
    int connected,wrong,blocked,energyFaces;
    int[] peers;
    void offer(Option o,int bit) { put(o, Math.max(0,get(o)) | bit); }
    int faces(Option o,int value,java.util.BitSet selected) {
        if (!o.cable() || get(o)<0) return 0;
        int bits=get(o);
        if ((o==Option.OPEN || o==Option.CLOSE) && value>=0) bits &= 1<<value;
        for (int side=0;side<6;side++) {
            if (peers[side]>=0 && !selected.get(peers[side])) bits &= ~(1<<side);
        }
        return bits;
    }
    String cableState() {
        if (get(Option.ENERGY)>0) return "待接";
        if (wrong!=0) return "朝向";
        if (blocked!=0) return "阻挡";
        return (energyFaces & connected)!=0?"已接":"线缆";
    }
    static String directions(int mask) {
        StringBuilder s=new StringBuilder();
        for(int i=0;i<6;i++) if((mask&(1<<i))!=0) s.append(Option.OPEN.choices[i]);
        return s.length()==0?"无":s.toString();
    }
    final int[] values=new int[Option.ALL.length];
    int x,y,z,meta,kind,mask,max,occupied;
    String name="",mode="";
    Row() { Arrays.fill(values,-1); }
    int get(Option o) { return values[o.ordinal()]; }
    void put(Option o,boolean b) { put(o,b?1:0); }
    void put(Option o,int n) { values[o.ordinal()]=n; }
    boolean can(Option o,int n,Row source) {
        if (get(o)<0 || n<0 || !o.accepts(n)) return false;
        if (o==Option.VOID) return (mask & (1<<n))!=0;
        if (o==Option.PARALLEL) return n<=max;
        if (o.template()) return source!=null && source!=this && source.get(o)==get(o);
        return true;
    }
    String current(Option o) {
        if (o.cable()) return "可选";
        if (o==Option.MODE) return mode;
        if (o.template() || o==Option.CHECK) return "可用";
        return o.format(get(o));
    }
    int stickCapacity(int action,Row template) {
        if(kind!=DATA || !mode.isEmpty()) return 0;
        int free=((1<<max)-1)&~occupied;
        if(action==Request.TAKE) return Integer.bitCount(mask);
        if(action==Request.COPY) return Integer.bitCount(free & template.mask);
        if(action==Request.FILL) return Integer.bitCount(free);
        return free==0?0:1;
    }
    String coords() { return x+","+y+","+z; }
    void write(PacketBuffer b) throws IOException {
        b.writeInt(x).writeInt(y).writeInt(z).writeInt(meta).writeInt(kind).writeInt(mask).writeInt(max);
        b.func_150785_a(shorten(name));
        b.func_150785_a(shorten(mode));
        if (kind==DATA) b.writeShort(occupied);
        if (kind==CABLE) {
            b.writeByte(connected).writeByte(wrong).writeByte(blocked).writeByte(energyFaces);
            for(int id:peers) b.writeShort(id);
        }
        for (int n:values) b.writeInt(n);
    }
    static Row read(PacketBuffer b) throws IOException {
        Row r=new Row();
        r.x=b.readInt(); r.y=b.readInt(); r.z=b.readInt();
        r.meta=b.readInt(); r.kind=b.readInt(); r.mask=b.readInt(); r.max=b.readInt();
        r.name=b.func_150789_c(96); r.mode=b.func_150789_c(96);
        if (r.kind==DATA) r.occupied=b.readUnsignedShort();
        if (r.kind==CABLE) {
            r.connected=b.readUnsignedByte(); r.wrong=b.readUnsignedByte();
            r.blocked=b.readUnsignedByte(); r.energyFaces=b.readUnsignedByte();
            r.peers=new int[6];
            for(int i=0;i<6;i++) r.peers[i]=b.readShort();
        }
        for (int i=0;i<r.values.length;i++) r.values[i]=b.readInt();
        return r;
    }
    private static String shorten(String s) { return s==null?"":s.substring(0,Math.min(s.length(),96)); }
}
