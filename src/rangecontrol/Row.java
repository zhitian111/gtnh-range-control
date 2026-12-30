package rangecontrol;

import java.util.Arrays;
import net.minecraft.network.PacketBuffer;
import java.io.IOException;

final class Row {
    static final int MULTI=1, SINGLE=2, ME=3;
    final int[] values=new int[Option.ALL.length];
    int x,y,z,meta,kind,mask,max;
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
        if (o==Option.MODE) return mode;
        if (o.template() || o==Option.CHECK) return "可用";
        return o.format(get(o));
    }
    String coords() { return x+","+y+","+z; }
    void write(PacketBuffer b) throws IOException {
        b.writeInt(x).writeInt(y).writeInt(z).writeInt(meta).writeInt(kind).writeInt(mask).writeInt(max);
        b.func_150785_a(shorten(name));
        b.func_150785_a(shorten(mode));
        for (int n:values) b.writeInt(n);
    }
    static Row read(PacketBuffer b) throws IOException {
        Row r=new Row();
        r.x=b.readInt(); r.y=b.readInt(); r.z=b.readInt();
        r.meta=b.readInt(); r.kind=b.readInt(); r.mask=b.readInt(); r.max=b.readInt();
        r.name=b.func_150789_c(96); r.mode=b.func_150789_c(96);
        for (int i=0;i<r.values.length;i++) r.values[i]=b.readInt();
        return r;
    }
    private static String shorten(String s) { return s==null?"":s.substring(0,Math.min(s.length(),96)); }
}
