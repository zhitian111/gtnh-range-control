package rangecontrol;

import java.util.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import gregtech.api.metatileentity.*;

// One per open container. Only the server tick reads the world.
final class Batch {
    final EntityPlayer player;
    final int slot;
    final World world;
    final List<Target> targets=new ArrayList<>();
    final Box original;
    int revision=new Random().nextInt();
    int changed,skipped,failed,unloaded,denied,errors;
    boolean truncated,ready,cables;
    int changedFaces;
    private int cx,cz,next;
    private Request job;
    private Iterator<?> tiles=Collections.emptyList().iterator();

    Batch(EntityPlayer p,ItemStack s) {
        player=p; slot=p.field_71071_by.field_70461_c; world=p.field_70170_p;
        original=Box.read(p,s);
        scan();
    }
    private void scan() {
        ready=truncated=false;
        unloaded=denied=errors=0;
        targets.clear();
        if (original!=null) { cx=original.x0>>4; cz=original.z0>>4; }
        tiles=Collections.emptyList().iterator();
        revision++;
    }
    boolean active() {
        return world==player.field_70170_p && original!=null && original.matches(player,slot);
    }
    boolean start(Request req) {
        if (!ready || !active() || req==null || !req.valid(revision,targets.size())) return false;
        if (!req.selected.isEmpty() && cables!=req.cables) return false;
        cables=req.cables;
        changed=skipped=failed=changedFaces=0;
        ready=false;
        if (req.selected.isEmpty()) scan();
        else { job=req; next=0; }
        return true;
    }
    void tick() {
        if (ready) return;
        if (!active()) {
            job=null; targets.clear(); ready=true; revision++;
            return;
        }
        if (job==null) scanTick();
        else applyTick();
    }
    private void scanTick() {
        int chunks=0;
        // A cable also checks its six neighbours and sometimes the other faces of a hatch.
        int budget=cables?16:128;
        for (int count=0;count<budget;) {
            if (tiles.hasNext()) {
                Object t=tiles.next();
                count++;
                if (cables ? t instanceof BaseMetaPipeEntity : t instanceof BaseMetaTileEntity) consider((CommonBaseMetaTileEntity)t);
                if (truncated) break;
            } else if (cx>(original.x1>>4)) break;
            else {
                if (++chunks>4) return;
                if (!world.func_72863_F().func_73149_a(cx,cz)) unloaded++;
                else {
                    Collection<?> entries=world.func_72964_e(cx,cz).field_150816_i.values();
                    tiles=new ArrayList<>(entries).iterator();
                }
                if (++cz>(original.z1>>4)) { cz=original.z0>>4; cx++; }
            }
            if (count==budget) return;
        }
        tiles=Collections.emptyList().iterator();
        targets.sort(Comparator.comparingInt((Target t)->t.row.kind).thenComparingInt(t->t.row.meta)
            .thenComparingInt(t->t.row.y).thenComparingInt(t->t.row.x).thenComparingInt(t->t.row.z));
        if (cables) {
            Map<CommonBaseMetaTileEntity,Integer> ids=new IdentityHashMap<>();
            for (int i=0;i<targets.size();i++) ids.put(targets.get(i).tile,i);
            for (int i=0;i<targets.size();i++) targets.get(i).links.indexPeers(ids,i);
        }
        ready=true;
    }
    private void consider(CommonBaseMetaTileEntity tile) {
        if (!original.contains(tile.field_145851_c,tile.field_145848_d,tile.field_145849_e)) return;
        try {
            Target t=new Target(tile);
            if (t.row.kind==0 || cables!=(t.row.kind==Row.CABLE)) return;
            if (!t.valid(player,original)) { denied++; return; }
            if (targets.size()>=Request.LIMIT) { truncated=true; return; }
            if (cables) t.links=new CableLinks(t,player,original);
            else {
                t.inspect(t.row);
                BaseMetaTileEntity base=(BaseMetaTileEntity)tile;
                t.row.name=base.hasCustomName()?base.getCustomName():"";
            }
            targets.add(t);
        } catch (Exception | LinkageError e) {
            if (++errors==1) RangeControl.LOG.warn("Unable to inspect GT machine",e);
        }
    }
    private void applyTick() {
        Target source=job.source<0?null:targets.get(job.source);
        for (int i=0;i<16;i++) {
            int index=job.selected.nextSetBit(next);
            if (index<0) { job=null; scan(); return; }
            next=index+1;
            Target t=targets.get(index);
            try {
                if (t.valid(player,original) && (source==null || source.valid(player,original))
                        && (cables ? connect(t) : t.apply(job.changes,source))) changed++;
                else skipped++;
            } catch (Exception | LinkageError e) {
                if (++failed==1) RangeControl.LOG.warn("GT settings failed at "+t.row.coords(),e);
            }
        }
    }
    private boolean connect(Target t) {
        int n=t.links.apply(job,player,original);
        changedFaces+=n;
        return n>0;
    }
    String summary() {
        String s=(cables?"线缆 ":"设备 ")+targets.size()+(truncated?"（列表已截断）":"");
        if (unloaded>0) s+=" 未载区块 "+unloaded;
        if (denied>0) s+=" 无权/失效 "+denied;
        if (errors>0) s+=" 读取失败 "+errors;
        if (changed+skipped+failed>0) s+="  已改 "+changed+(cables?" 根 / "+changedFaces+" 处":"")+" 跳过 "+skipped+" 失败 "+failed;
        return s;
    }
}
