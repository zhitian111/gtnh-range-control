package rangecontrol;

import java.util.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import gregtech.api.metatileentity.BaseMetaTileEntity;

// One per open container. Only the server tick reads the world.
final class Batch {
    final EntityPlayer player;
    final int slot;
    final World world;
    final List<Target> targets=new ArrayList<>();
    final Box original;
    int revision=new Random().nextInt();
    int changed,skipped,failed,unloaded,denied,errors;
    boolean truncated,ready;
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
        changed=skipped=failed=0;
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
        for (int count=0;count<128;) {
            if (tiles.hasNext()) {
                Object t=tiles.next();
                count++;
                if (t instanceof BaseMetaTileEntity) consider((BaseMetaTileEntity)t);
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
            if (count==128) return;
        }
        tiles=Collections.emptyList().iterator();
        targets.sort(Comparator.comparingInt((Target t)->t.row.kind).thenComparingInt(t->t.row.meta)
            .thenComparingInt(t->t.row.y).thenComparingInt(t->t.row.x).thenComparingInt(t->t.row.z));
        ready=true;
    }
    private void consider(BaseMetaTileEntity tile) {
        if (!original.contains(tile.field_145851_c,tile.field_145848_d,tile.field_145849_e)) return;
        try {
            Target t=new Target(tile);
            if (t.row.kind==0) return;
            if (!t.valid(player,original)) { denied++; return; }
            if (targets.size()>=Request.LIMIT) { truncated=true; return; }
            t.inspect(t.row);
            t.row.name=tile.hasCustomName()?tile.getCustomName():"";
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
                        && t.apply(job.changes,source)) changed++;
                else skipped++;
            } catch (Exception | LinkageError e) {
                if (++failed==1) RangeControl.LOG.warn("GT settings failed at "+t.row.coords(),e);
            }
        }
    }
    String summary() {
        String s="设备 "+targets.size()+(truncated?"（列表已截断）":"");
        if (unloaded>0) s+=" 未载区块 "+unloaded;
        if (denied>0) s+=" 无权/失效 "+denied;
        if (errors>0) s+=" 读取失败 "+errors;
        if (changed+skipped+failed>0) s+="  已改 "+changed+" 跳过 "+skipped+" 失败 "+failed;
        return s;
    }
}
