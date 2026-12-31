package rangecontrol;

import java.util.ArrayList;
import java.util.List;
import appeng.api.AEApi;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.security.ISecurityGrid;
import appeng.me.GridAccessException;
import appeng.tile.storage.TileChest;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

/** One group of identical cells or data sticks in the player's main inventory, captured at scan time. */
final class CellSupply {
    static final int SLOT=1; // Slot 0 is the ME chest's import buffer.
    final int type;
    int count;
    long slots;
    private final ItemStack sample;

    private CellSupply(int type,ItemStack sample) {
        this.type=type;
        this.sample=sample;
    }

    static int type(ItemStack s) {
        return s==null?0:(Item.func_150891_b(s.func_77973_b())<<16)|(s.func_77960_j()&65535);
    }

    static boolean permitted(TileChest chest,EntityPlayer player) {
        try {
            ISecurityGrid security=chest.getProxy().getSecurity();
            return security!=null && security.hasPermission(player,SecurityPermissions.BUILD)
                && security.hasPermission(player,SecurityPermissions.EXTRACT)
                && security.hasPermission(player,SecurityPermissions.INJECT);
        } catch (GridAccessException unavailable) {
            return false;
        }
    }

    private boolean matches(ItemStack stack) {
        return stack!=null && stack.field_77994_a>0 && sample.func_77969_a(stack)
            && ItemStack.func_77970_a(sample,stack);
    }

    boolean offers(int slot,ItemStack stack) {
        return (slots&(1L<<slot))!=0 && matches(stack);
    }

    boolean blank;
    int recipeOutput;
    static List<CellSupply> scan(EntityPlayer player,boolean sticks) {
        List<CellSupply> stocks=new ArrayList<>();
        ItemStack[] bag=player.field_71071_by.field_70462_a;
        for(int i=0;i<Math.min(36,bag.length);i++) {
            ItemStack s=bag[i];
            if(sticks ? !StickSlots.stick(s) :
                s==null || s.field_77994_a<1 || !AEApi.instance().registries().cell().isCellHandled(s)) continue;
            CellSupply stock=null;
            for(CellSupply group:stocks) if(group.matches(s)) { stock=group; break; }
            if(stock==null) {
                stock=new CellSupply(type(s),s.func_77946_l());
                stock.blank=sticks && s.func_77978_p()==null;
                if(sticks && !stock.blank)
                    stock.recipeOutput=type(gregtech.api.util.AssemblyLineUtils.getDataStickOutput(s));
                stocks.add(stock);
            }
            stock.slots|=1L<<i;
            stock.count+=s.field_77994_a;
        }
        return stocks;
    }

    // Never send storage contents, partition lists or other cell NBT to the GUI.
    void write(PacketBuffer b) { b.writeInt(type).writeInt(count).writeLong(slots); }
    static CellSupply read(PacketBuffer b) {
        CellSupply s=new CellSupply(b.readInt(),null);
        s.count=b.readInt();
        s.slots=b.readLong();
        return s;
    }

    boolean install(EntityPlayer player,Target target) {
        TileChest chest=target.chest;
        ItemStack old=chest.func_70301_a(SLOT);
        // Allow a live network to update the contents, but never remove a different cell.
        if(old!=target.originalCell || (old!=null && (old.field_77994_a!=1 || type(old)!=target.row.meta))) return false;
        ItemStack[] bag=player.field_71071_by.field_70462_a;
        int from=-1,empty=-1;
        for(int i=0;i<Math.min(36,bag.length);i++) {
            if(bag[i]==null && empty<0) empty=i;
            if((slots&(1L<<i))!=0 && matches(bag[i])) {
                from=i;
                if(bag[i].field_77994_a==1) break;
            }
        }
        if(from<0) return false;
        ItemStack stack=bag[from];
        boolean single=stack.field_77994_a==1;
        int back=single?from:empty;
        if(old!=null && back<0) return false;
        ItemStack probe=stack.func_77946_l();
        probe.field_77994_a=1;
        if(!chest.func_102007_a(SLOT,probe,0)) return false;

        // The AE setter publishes network events after it updates the slot. Even if a listener
        // throws, reconcile ownership with the actual slot before leaving the server tick.
        ItemStack incoming=single?stack:stack.func_77979_a(1);
        if(single) bag[from]=null;
        try {
            chest.func_70299_a(SLOT,incoming);
        } finally {
            if(chest.func_70301_a(SLOT)==old) {
                if(single) bag[from]=stack;
                else stack.field_77994_a++;
            } else {
                if(old!=null) bag[back]=old;
                if(single) slots&=~(1L<<from);
                count--;
                player.field_71071_by.func_70296_d();
                chest.func_70296_d();
            }
        }
        return chest.func_70301_a(SLOT)==incoming;
    }
}
