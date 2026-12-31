package rangecontrol;

import java.util.List;
import gregtech.api.enums.ItemList;
import gregtech.api.metatileentity.implementations.MTEHatchDataAccess;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** A server-only snapshot of a physical data access hatch. Never trust client-supplied item data. */
final class StickSlots {
    private final MTEHatchDataAccess hatch;
    private final ItemStack[] original;

    static boolean stick(ItemStack s) {
        return s!=null && s.field_77994_a>0 && ItemList.Tool_DataStick.isStackEqual(s,false,true);
    }

    StickSlots(Target target) {
        hatch=(MTEHatchDataAccess)target.machine;
        Row row=target.row;
        row.max=hatch.getInventoryHandler().getSlots();
        original=new ItemStack[row.max];
        for(int i=0;i<row.max;i++) {
            ItemStack s=get(i);
            if(s==null) continue;
            original[i]=s.func_77946_l();
            row.occupied|=1<<i;
            if(stick(s) && s.field_77994_a==1) row.mask|=1<<i;
        }
        if(hatch.getBaseMetaTileEntity().isActive()) row.mode="忙";
    }

    private ItemStack get(int i) { return hatch.getInventoryHandler().getStackInSlot(i); }

    private boolean unchanged() {
        if(original.length!=hatch.getInventoryHandler().getSlots()) return false;
        for(int i=0;i<original.length;i++)
            if(!ItemStack.func_77989_b(original[i],get(i))) return false;
        return true;
    }

    int apply(EntityPlayer player,List<CellSupply> stock,int action,Target source) {
        if(!unchanged() || hatch.getBaseMetaTileEntity().isActive()) return 0;
        if(source!=null && !source.sticks.unchanged()) return 0;
        ItemStack[] bag=player.field_71071_by.field_70462_a;
        int changed=0;
        for(int i=0;i<original.length;i++) {
            if(action==Request.TAKE) {
                ItemStack old=get(i);
                if(!stick(old) || old.field_77994_a!=1) continue;
                int back=player.field_71071_by.func_70447_i();
                if(back<0) break;
                if(move(player,i,null,back,old)) changed++;
                continue;
            }
            if(get(i)!=null) continue;
            ItemStack template=null;
            if(action==Request.COPY) {
                if((source.row.mask&(1<<i))==0) continue;
                template=source.sticks.original[i];
            }
            // Iterate bag slots first so interleaved groups keep the player's order.
            int from=-1;
            for(int j=0;j<Math.min(36,bag.length);j++) {
                if(!stick(bag[j]) || (template!=null && bag[j].func_77978_p()!=null)) continue;
                if(action>=0 ? stock.get(action).offers(j,bag[j]) : offered(stock,j,bag[j])) {
                    from=j;
                    break;
                }
            }
            if(from<0) break;
            ItemStack incoming=(template==null?bag[from]:template).func_77946_l();
            incoming.field_77994_a=1;
            ItemStack rest=bag[from].func_77946_l();
            rest.field_77994_a--;
            if(move(player,i,incoming,from,rest.field_77994_a==0?null:rest)) changed++;
            if(action>=0) break;
        }
        return changed;
    }

    private static boolean offered(List<CellSupply> stock,int slot,ItemStack s) {
        for(CellSupply group:stock) if(group.offers(slot,s)) return true;
        return false;
    }

    // The GT GUI handler invalidates the assembly line's cached recipes on writes.
    private boolean move(EntityPlayer player,int slot,ItemStack value,int bagSlot,ItemStack replacement) {
        try {
            hatch.getInventoryHandler().setStackInSlot(slot,value);
        } finally {
            if(get(slot)==value) {
                player.field_71071_by.field_70462_a[bagSlot]=replacement;
                player.field_71071_by.func_70296_d();
                hatch.getBaseMetaTileEntity().func_70296_d();
            }
        }
        return get(slot)==value;
    }
}
