package rangecontrol;

import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.network.PacketBuffer;

final class Request {
    static final int LIMIT=512;
    // The signed supply selector reserves negative values for whole-hatch actions.
    static final int TAKE=-2, COPY=-3, FILL=-4;
    final int revision,source;
    final BitSet selected;
    int page,cell=-1;
    final int[] changes=new int[Option.ALL.length];

    Request(int revision,int source,BitSet selected) {
        this.revision=revision;
        this.source=source;
        this.selected=(BitSet)selected.clone();
        Arrays.fill(changes,-1);
    }
    static Request scan(int revision,int page) {
        Request r=new Request(revision,-1,new BitSet());
        r.page=page;
        return r;
    }
    Option cableAction() {
        for (Option o:Option.ALL) if (o.cable() && changes[o.ordinal()]>=0) return o;
        return null;
    }
    void write(PacketBuffer b) {
        b.writeByte(page).writeByte(cell);
        b.writeInt(revision).writeInt(source);
        long[] words=selected.toLongArray();
        for (int i=0;i<LIMIT/64;i++) b.writeLong(i<words.length?words[i]:0L);
        for (int v:changes) b.writeInt(v);
    }
    static Request read(PacketBuffer b) {
        if (b.readableBytes()!=10+LIMIT/8+Option.ALL.length*4) return null;
        int page=b.readByte(),cell=b.readByte();
        int rev=b.readInt(), source=b.readInt();
        long[] words=new long[LIMIT/64];
        for (int i=0;i<words.length;i++) words[i]=b.readLong();
        Request req=new Request(rev,source,BitSet.valueOf(words));
        req.page=page; req.cell=cell;
        for (int i=0;i<req.changes.length;i++) req.changes[i]=b.readInt();
        return req;
    }
    boolean valid(int current,int size) {
        if (revision!=current || source< -1 || source>=size || selected.length()>size) return false;
        if (page==Row.DATA) {
            for (int change:changes) if (change!=-1) return false;
            if (cell<FILL || cell>=36 || (source>=0)!=(cell==COPY)) return false;
            if (source>=0 && selected.get(source)) return false;
            return (cell==-1)==selected.isEmpty();
        }
        boolean cables=page==Row.CABLE;
        if (page!=0 && !cables && page!=Row.CHEST) return false;
        if (page!=0 && source!=-1) return false;
        if (cell< -1 || cell>=36 || (page!=Row.CHEST && cell!=-1)) return false;
        boolean any=false;
        for (Option o:Option.ALL) {
            int v=changes[o.ordinal()];
            if (!o.accepts(v)) return false;
            if (v<0) continue;
            if (page==Row.CHEST || o.cable()!=cables || (cables && any)) return false;
            any=true;
            if (o.template() && (source<0 || selected.get(source))) return false;
            if (o==Option.FILTER && changes[Option.AUTO.ordinal()]>=0) return false;
        }
        return (any || cell>=0)!=selected.isEmpty(); // An empty selection with no edits is a refresh.
    }
}
