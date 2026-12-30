package rangecontrol;

import java.io.File;
import java.util.*;
import net.minecraft.item.*;
import net.minecraft.item.crafting.*;
import net.minecraft.init.Items;
import net.minecraftforge.fluids.*;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import net.minecraft.world.*;
import net.minecraft.network.PacketBuffer;
import io.netty.buffer.Unpooled;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.*;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.MetaTileEntityIDs;
import static gregtech.api.enums.MetaTileEntityIDs.*;
import static rangecontrol.Option.*;
import gregtech.common.tileentities.machines.*;
import gregtech.api.metatileentity.BaseMetaTileEntity;

public class Integration {
    static final WorldServer w=DimensionManager.getWorld(0);
    static final FakePlayer p=new FakePlayer(w,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"RangeLab")) {
        @Override public void func_145747_a(net.minecraft.util.IChatComponent message) {}
    };
    static final ItemStack tool=new ItemStack(RangeControl.tool);
    static Batch job;
    static void check(boolean test,String reason) {
        if (!test) throw new AssertionError(reason);
    }
    static BaseMetaTileEntity tile(int x) { return (BaseMetaTileEntity)w.func_147438_o(x,100,0); }
    static void place(int x,MetaTileEntityIDs type) throws Exception {
        ItemStack s=new ItemStack(GregTechAPI.sBlockMachines,1,type.ID);
        s.func_77973_b().getClass().getMethod("placeBlockAt",ItemStack.class, net.minecraft.entity.player.EntityPlayer.class,
            World.class,int.class,int.class,int.class,int.class,float.class,float.class,float.class,int.class)
            .invoke(s.func_77973_b(),s,p,w,x,100,0,1,0f,0f,0f,type.ID);
        check(tile(x).getMetaTileID()==type.ID,"place "+type+" at x="+x);
    }
    static void choose(int a,int b) {
        for(int x:new int[]{a,b}) RangeControl.tool.onItemUseFirst(tool,p,w,x,100,0,1,0f,0f,0f);
    }
    static void finish() {
        for (int i=0;i<200 && !job.ready;i++) job.tick();
        check(job.ready,"batch timeout");
        System.out.println("RCLAB "+job.summary());
    }
    static int index(int x) {
        for(int i=0;i<job.targets.size();i++) if (job.targets.get(i).row.x==x) return i;
        throw new AssertionError("missing "+x);
    }
    static Row row(int x) { return job.targets.get(index(x)).row; }
    static Request select(int source,int... xs) {
        BitSet bits=new BitSet();
        for(int x:xs) bits.set(index(x));
        return new Request(job.revision,source<0?-1:index(source),bits);
    }
    static void apply(Request req,Object... fields) {
        for(int i=0;i<fields.length;i+=2) req.changes[((Option)fields[i]).ordinal()]=(Integer)fields[i+1];
        PacketBuffer buf=new PacketBuffer(Unpooled.buffer());
        req.write(buf);
        check(job.start(Request.read(buf)),"submit");
        buf.release();
        finish();
        check(job.failed==0 && !job.start(req),"no failure, stale rejected");
    }
    public static void run() throws Exception {
        p.func_70107_b(2,101,0);
        p.field_71071_by.field_70462_a[p.field_71071_by.field_70461_c]=tool;
        boolean recipe=false;
        for (Object recipeObject:CraftingManager.func_77594_a().func_77592_b()) {
            ItemStack result=((IRecipe)recipeObject).func_77571_b();
            if(result!=null && result.func_77973_b()==RangeControl.tool) recipe=true;
        }
        for(Item i:new Item[]{Items.field_151132_bS,Items.field_151045_i,Items.field_151079_bi,Items.field_151107_aW})
            System.out.println("RCLAB ingredient "+i.func_77658_a());
        check(recipe,"recipe survived GT postinit");
        choose(0,128);
        check(Box.read(p,tool)==null,"oversized box");
        choose(10,0);
        boolean reload=new File("test.reload").exists();
        // Prepare the fixture and its neighbors before GT starts asynchronous machine updates.
        for (int cx=-1;cx<=3;cx++) for (int cz=-1;cz<=1;cz++) w.field_73059_b.func_73158_c(cx,cz);
        if(!reload) {
            int x=0;
            for(MetaTileEntityIDs id:new MetaTileEntityIDs[]{CircuitAssemblyLine,MegaBlastFurnace,
                CHEMICAL_REACTOR_LV,INPUT_BUS_ME_ADVANCED,INPUT_HATCH_ME_ADVANCED,INPUT_BUS_ME,
                OUTPUT_BUS_ME,CRAFTING_INPUT_ME,INPUT_HATCH_ME,OUTPUT_HATCH_ME,VACUUM_FREEZER_CONTROLLER,
                CHEMICAL_REACTOR_LV}) place(x++,id);
        }
        job=new Batch(p,tool);
        finish();
        for(Target t:job.targets) {
            PacketBuffer buf=new PacketBuffer(Unpooled.buffer());
            t.row.write(buf);
            Row decoded=Row.read(buf);
            buf.release();
            check(Arrays.equals(decoded.values,t.row.values),"snapshot");
            System.out.println("RCLAB "+decoded.x+" "+t.machine.getClass().getSimpleName()+" "+Arrays.toString(decoded.values));
        }
        check(job.targets.size()==11,"11 machines");
        if(reload) {
            check(row(3).get(ITEM_MIN)==66 && row(4).get(FLUID_MIN)==4000,"persist ME settings");
            check(row(2).get(POWER)==0,"persist single power");
            System.out.println("RCLAB reload OK");
            return;
        }
        // A vanilla use packet may replace the stack while keeping the same item and tag.
        p.field_71071_by.field_70462_a[p.field_71071_by.field_70461_c]=tool.func_77946_l();
        check(job.active(),"vanilla stack copy");
        p.field_71071_by.field_70462_a[p.field_71071_by.field_70461_c]=tool;
        int before=row(1).get(POWER);
        apply(select(-1,0,2,3),POWER,0);
        check(row(0).get(POWER)==0 && row(1).get(POWER)==before && row(2).get(POWER)==0,"subset");
        apply(select(-1,0,1),POWER,1,BATCH,1,LOCK,1,SPLIT,1,VOID,3,MUTE,1);
        check(row(0).get(POWER)==1 && row(1).get(POWER)==1 && row(1).get(BATCH)==1,"multiblock settings");
        check(row(5).get(AUTO)<0 && row(6).get(CELL)>=0 && row(9).get(CELL)>=0,"ME capabilities");
        apply(select(-1,3,4,5,6,7,8,9),ITEM_MIN,66,FLUID_MIN,4000,INTERVAL,37,FAST,1,SIDES,1,OPTIMIZE,0);
        check(row(3).get(ITEM_MIN)==66 && row(4).get(FLUID_MIN)==4000 && row(7).get(OPTIMIZE)==0 &&
            row(4).get(INTERVAL)==37 && row(3).get(FAST)==1 && row(5).get(SIDES)==1,"ME settings");
        apply(select(-1,3,4),AUTO,1);
        check(row(3).get(AUTO)==1 && row(4).get(FILTER)==-1,"ME auto");
        apply(select(-1,3,4),AUTO,0);
        MTEHatchInputBusME bus=(MTEHatchInputBusME)tile(5).getMetaTileEntity();
        bus.mInventory[0]=new ItemStack(net.minecraft.init.Items.field_151045_i);
        bus.mInventory[bus.getCircuitSlot()]=gregtech.api.util.GTUtility.getIntegratedCircuit(7);
        apply(select(5,3,4),FILTER,0,CIRCUIT,0);
        MTEHatchInputBusME copy=(MTEHatchInputBusME)tile(3).getMetaTileEntity();
        check(copy.mInventory[0]!=null && copy.mInventory[0]!=bus.mInventory[0] &&
            copy.mInventory[copy.getCircuitSlot()].func_77960_j()==7 && job.changed==1,"ghost copy");
        FluidStack[] fluids=(FluidStack[])Inputs.HATCH.fluids.get(tile(8).getMetaTileEntity());
        fluids[15]=new FluidStack(FluidRegistry.WATER,1000);
        apply(select(8,4,5),FILTER,0);
        FluidStack[] cloned=(FluidStack[])Inputs.HATCH.fluids.get(tile(4).getMetaTileEntity());
        check(cloned[15]!=fluids[15] && fluids[15].isFluidEqual(cloned[15]) && job.changed==1,"fluid template");
        apply(select(-1,1),PARALLEL,2,BATCH,0,SPLIT,0);
        check(row(1).get(PARALLEL)==2 && row(1).get(BATCH)==0 && row(1).get(SPLIT)==0,"parallel");
        MTEMultiBlockBase mb=(MTEMultiBlockBase)tile(1).getMetaTileEntity();
        mb.setStructureUpdateTime(-21);
        apply(select(-1,1),CHECK,0);
        check(mb.getStructureUpdateTime()==1,"structure check");
        apply(select(-1,1),CHECK,0);
        check(job.changed==0,"structure cooldown");
        java.lang.reflect.Field lock=BaseMetaTileEntity.class.getDeclaredField("mLockUpgrade");
        lock.setAccessible(true);
        tile(10).setOwnerUuid(UUID.randomUUID());
        lock.setBoolean(tile(10),true);
        apply(select(-1,10),POWER,0);
        check(job.denied==1 && job.skipped==1 && tile(10).isAllowedToWork(),"access changed");
        lock.setBoolean(tile(10),false);
        apply(select(-1));
        Request bad=select(-1,3);
        bad.changes[INTERVAL.ordinal()]=0;
        check(!job.start(bad),"invalid value");
        Request stale=select(-1,10);
        w.func_147468_f(10,100,0);
        place(10,VACUUM_FREEZER_CONTROLLER);
        apply(stale,POWER,0);
        check(job.skipped==1,"replaced target");
        for(int x=12;x<=36;x++) place(x,x==36?Industrial_WashPlant:CHEMICAL_REACTOR_LV);
        choose(0,36);
        job=new Batch(p,tool);
        finish();
        check(job.targets.size()==37,"scan across chunks");
        int mode=row(36).get(MODE);
        check(mode>=0,"mode support");
        apply(select(-1,36),MODE,0);
        check(row(36).get(MODE)!=mode,"switch mode");
        BitSet many=new BitSet();
        for(int x=12;x<36;x++) many.set(index(x));
        Request large=new Request(job.revision,-1,many);
        large.changes[POWER.ordinal()]=0;
        check(job.start(large),"start large");
        job.tick();
        check(job.changed==16 && !job.ready,"tick budget");
        finish();
        check(job.changed==24,"multi-tick apply");
        Request stop=select(-1,2);
        stop.changes[POWER.ordinal()]=1;
        check(job.start(stop),"start");
        p.field_71071_by.field_70462_a[p.field_71071_by.field_70461_c]=null;
        finish();
        check(!tile(2).isAllowedToWork(),"cancel");
    }
}
