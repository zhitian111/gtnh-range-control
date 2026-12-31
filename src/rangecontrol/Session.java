package rangecontrol;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

final class Session extends SyncHandler {
    private final Batch batch;
    private final AtomicReference<Request> pending=new AtomicReference<>();
    private int sent=-1;

    final List<Row> rows=new ArrayList<>();
    int revision;
    boolean busy=true;
    int page;
    final List<CellSupply> stock=new ArrayList<>();
    boolean cables() { return page==Row.CABLE; }
    boolean data() { return page==Row.DATA; }
    boolean chests() { return page==Row.CHEST; }
    String status="正在扫描…";
    Runnable refresh=()->{};

    Session(EntityPlayer p, ItemStack s) {
        batch=p.field_70170_p.field_72995_K?null:new Batch(p,s);
    }
    void submit(Request req) {
        if (busy) return;
        busy=true;
        status="处理中，请保持界面打开…";
        syncToServer(0,req::write);
    }
    @Override public void readOnServer(int id,PacketBuffer b) {
        if (id==0) pending.compareAndSet(null,Request.read(b));
    }
    @Override public void detectAndSendChanges(boolean init) {
        if (batch==null) return;
        Request req=pending.getAndSet(null);
        if (req!=null && batch.ready && sent>=batch.targets.size()) {
            if (batch.start(req)) sent=-1;
            else syncToClient(2);
        }
        batch.tick();
        if (!batch.ready) return;
        if (sent<0) {
            syncToClient(0,b->{
                b.writeInt(batch.revision).writeByte(batch.page).writeByte(batch.stock.size());
                for(CellSupply group:batch.stock) {
                    group.write(b);
                    if(batch.data()) b.writeBoolean(group.blank).writeInt(group.recipeOutput);
                }
            });
            sent=0;
        } else if (sent>=batch.targets.size()) return;
        int start=sent,end=Math.min(start+24,batch.targets.size());
        syncToClient(1,b->{
            b.writeInt(end-start);
            for(int i=start;i<end;i++) batch.targets.get(i).row.write(b);
            b.writeBoolean(end==batch.targets.size());
            if (end==batch.targets.size()) b.func_150785_a(batch.summary());
        });
        sent=end;
    }
    @Override public void readOnClient(int id,PacketBuffer b) throws IOException {
        if (id==0) {
            revision=b.readInt(); page=b.readUnsignedByte(); rows.clear(); busy=true;
            stock.clear();
            for(int n=b.readUnsignedByte();n>0;n--) {
                CellSupply group=CellSupply.read(b);
                if(data()) {
                    group.blank=b.readBoolean();
                    group.recipeOutput=b.readInt();
                }
                stock.add(group);
            }
        } else if (id==1) {
            int count=b.readInt();
            for(int i=0;i<count;i++) rows.add(Row.read(b));
            if (b.readBoolean()) {
                status=b.func_150789_c(256);
                busy=false;
                refresh.run();
            }
        } else if (id==2) {
            busy=false; status="请求失效，请刷新后重试";
        }
    }
}
