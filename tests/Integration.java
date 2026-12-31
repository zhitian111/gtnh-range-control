package rangecontrol;

import java.io.File;
import java.util.*;
import net.minecraft.item.*;
import static net.minecraftforge.common.util.ForgeDirection.*;
import gregtech.api.metatileentity.BaseMetaPipeEntity;
import gregtech.api.metatileentity.implementations.MTECable;
import gregtech.api.metatileentity.implementations.MTEHatchDataAccess;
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
        placeId(x,type.ID);
        check(tile(x).getMetaTileID()==type.ID,"place "+type+" at x="+x);
    }
    static void placeId(int x,int id) throws Exception {
        ItemStack s=new ItemStack(GregTechAPI.sBlockMachines,1,id);
        // This fixture runs at END, after GT releases its normal tick lock. Avoid a concurrent
        // RunnableMachineUpdate reading a newly placed neighbour before GT sets its meta ID.
        java.util.concurrent.locks.Lock lock=gregtech.GTMod.proxy.TICK_LOCK;
        lock.lock();
        try {
            s.func_77973_b().getClass().getMethod("placeBlockAt",ItemStack.class, net.minecraft.entity.player.EntityPlayer.class,
                World.class,int.class,int.class,int.class,int.class,float.class,float.class,float.class,int.class)
                .invoke(s.func_77973_b(),s,p,w,x,100,0,1,0f,0f,0f,id);
        } finally {
            lock.unlock();
        }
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
        Request req=new Request(job.revision,source<0?-1:index(source),bits);
        req.page=job.page;
        return req;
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
            check(cable(41).isConnectedAtSide(WEST) && cable(41).isConnectedAtSide(EAST),"saved connections");
            check(tile(45).getFrontFacing()==WEST,"saved rotation");
            check(chest(-14).func_70301_a(1).func_77969_a(appeng.api.AEApi.instance().definitions().items().cell4k().maybeStack(1).get())
                && chest(-5).func_70301_a(1).func_82833_r().equals("partition-B"),"saved ME cells");
            check(stored(38,2,74) && stored(39,2,87),"saved data sticks");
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
        for(int x=0;x<=36;x++) index(x);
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

        sticks();
        cables();
        cells();
        choose(0,36);
        job=new Batch(p,tool);
        finish();
        Request stop=select(-1,2);
        stop.changes[POWER.ordinal()]=1;
        check(job.start(stop),"start");
        p.field_71071_by.field_70462_a[p.field_71071_by.field_70461_c]=null;
        finish();
        check(!tile(2).isAllowedToWork(),"cancel");
    }

    static MTECable cable(int x) {
        return (MTECable)((BaseMetaPipeEntity)w.func_147438_o(x,100,0)).getMetaTileEntity();
    }
    static appeng.tile.storage.TileChest chest(int x) {
        return (appeng.tile.storage.TileChest)w.func_147438_o(x,100,0);
    }
    static Request swap(int slot,int... xs) {
        Request req=select(-1,xs);
        for(int i=0;i<job.stock.size();i++) if((job.stock.get(i).slots&(1L<<slot))!=0) {
            req.cell=i;
            return req;
        }
        throw new AssertionError("missing supply at "+slot);
    }
    static void cells() throws Exception {
        appeng.api.IAppEngApi api=appeng.api.AEApi.instance();
        appeng.api.definitions.IItems items=api.definitions().items();
        for(int x=-14;x<=-5;x+=3) {
            w.func_147468_f(x,100,0);
            w.func_147449_b(x,100,0,api.definitions().blocks().chest().maybeBlock().get());
            chest(x).onReady();
        }
        ItemStack old=items.cell1k().maybeStack(1).get();
        appeng.api.storage.IMEInventoryHandler storage=api.registries().cell().getCellInventory(old,null,
            appeng.api.storage.StorageChannel.ITEMS);
        appeng.api.storage.data.IAEItemStack content=api.storage().createItemStack(new ItemStack(Items.field_151045_i,37));
        check(storage.injectItems(content,appeng.api.config.Actionable.MODULATE,
            new appeng.api.networking.security.BaseActionSource())==null,"write test cell");
        chest(-14).func_70299_a(1,old);
        chest(-11).func_70299_a(1,items.cell1k().maybeStack(1).get());
        chest(-8).func_70299_a(1,items.cell16k().maybeStack(1).get());
        ItemStack[] bag=p.field_71071_by.field_70462_a;
        for(int i=1;i<36;i++) bag[i]=new ItemStack(Items.field_151045_i);
        bag[1]=items.cell4k().maybeStack(1).get();
        bag[2]=bag[1].func_77946_l();
        bag[3]=bag[1].func_77946_l().func_151001_c("partition-A");
        choose(-14,-5);
        job=new Batch(p,tool);
        finish();
        check(job.targets.isEmpty(),"chests excluded from GT machines");
        apply(Request.scan(job.revision,Row.CHEST));
        for (int x=-14;x<=-5;x+=3)
            System.out.println("RCLAB chest "+x+" valid="+new Target(chest(x)).valid(p,job.original)+
                " grid="+CellSupply.permitted(chest(x),p)+" ready="+chest(x).getProxy().isReady());
        check(job.chests() && job.errors==0 && job.targets.size()==4 && row(-5).meta==0,"chest listing");
        check(job.stock.size()==2 && job.stock.get(0).count==2,"separate NBT supplies");
        PacketBuffer buf=new PacketBuffer(Unpooled.buffer());
        job.stock.get(0).write(buf);
        CellSupply offer=CellSupply.read(buf);
        check(buf.readableBytes()==0 && offer.slots==6 && offer.count==2 && offer.type==CellSupply.type(bag[1]),"stock sync");
        buf.release();
        check(!job.start(swap(1,-14,-11,-8)),"short supply");
        ItemStack other=chest(-8).func_70301_a(1);
        ItemStack fresh=bag[1];
        apply(swap(1,-14,-11));
        check(job.changed==2 && bag[1]==old && chest(-14).func_70301_a(1)==fresh &&
            chest(-8).func_70301_a(1)==other && chest(-5).func_70301_a(1)==null,"swap only selected, full inventory");
        storage=api.registries().cell().getCellInventory(bag[1],null,appeng.api.storage.StorageChannel.ITEMS);
        check(storage.extractItems(content,appeng.api.config.Actionable.SIMULATE,
            new appeng.api.networking.security.BaseActionSource()).getStackSize()==37,"old content returned");
        Request stale=swap(3,-8);
        ItemStack different=items.cell16k().maybeStack(1).get();
        chest(-8).func_70299_a(1,different);
        apply(stale);
        check(job.skipped==1 && chest(-8).func_70301_a(1)==different,"other player changed cell");
        stale=swap(3,-8);
        bag[3].func_151001_c("partition-B");
        apply(stale);
        check(job.skipped==1 && chest(-8).func_70301_a(1)==different,"inventory changed");
        apply(swap(3,-5));
        check(job.changed==1 && bag[3]==null && chest(-5).func_70301_a(1).func_82833_r().equals("partition-B"),"fill empty");
        // An AE2FC fluid cell must retain its contents when the chest switches channels.
        ItemStack fluid=new ItemStack(com.glodblock.github.loader.ItemAndBlockHolder.CELL1K);
        appeng.api.storage.data.IAEFluidStack water=api.storage().createFluidStack(new FluidStack(FluidRegistry.WATER,3000));
        storage=api.registries().cell().getCellInventory(fluid,null,appeng.api.storage.StorageChannel.FLUIDS);
        check(storage.injectItems(water,appeng.api.config.Actionable.MODULATE,
            new appeng.api.networking.security.BaseActionSource())==null,"write fluid cell");
        bag[3]=fluid;
        apply(Request.scan(job.revision,Row.CHEST));
        apply(swap(3,-8));
        check(chest(-8).func_70301_a(1)==fluid && bag[3]==different,"insert fluid cell");
        apply(swap(3,-8));
        check(chest(-8).func_70301_a(1)==different && bag[3]==fluid,"return fluid cell");
        storage=api.registries().cell().getCellInventory(bag[3],null,appeng.api.storage.StorageChannel.FLUIDS);
        check(storage.extractItems(water,appeng.api.config.Actionable.SIMULATE,
            new appeng.api.networking.security.BaseActionSource()).getStackSize()==3000,"fluid content returned");
        System.out.println("RCLAB fluid cell exchange OK");
        System.out.println("RCLAB ME cell exchange OK");
    }

    static MTEHatchDataAccess data(int x) {
        return (MTEHatchDataAccess)tile(x).getMetaTileEntity();
    }
    // GT writes lastUpdate on generation. Match the actual source, including that timestamp.
    static ItemStack recipeStick;
    static ItemStack stick(int id) {
        ItemStack s=gregtech.api.enums.ItemList.Tool_DataStick.get(1);
        if(id==73) {
            if(recipeStick!=null) return recipeStick.func_77946_l();
            check(gregtech.api.util.AssemblyLineUtils.setAssemblyLineRecipeOnDataStick(s,
                gregtech.api.util.GTRecipe.RecipeAssemblyLine.sAssemblylineRecipes.get(0)),"prepare recipe");
            recipeStick=s.func_77946_l();
        } else if(id>0) {
            net.minecraft.nbt.NBTTagCompound tag=new net.minecraft.nbt.NBTTagCompound();
            tag.func_74768_a("labData",id);
            s.func_77982_d(tag);
        }
        return s;
    }
    static Request sticks(int action,int... xs) {
        Request r=select(action==Request.COPY?37:-1,xs);
        r.cell=action;
        return r;
    }
    static boolean stored(int x,int slot,int id) {
        return ItemStack.func_77989_b(data(x).getInventoryHandler().getStackInSlot(slot),stick(id));
    }
    static void sticks() throws Exception {
        place(37,DATA_ACCESS_HATCH);
        place(38,ADVANCED_DATA_ACCESS_HATCH);
        place(39,AUTOMATABLE_DATA_ACCESS_HATCH);
        data(37).getInventoryHandler().setStackInSlot(2,stick(73));
        ItemStack[] bag=p.field_71071_by.field_70462_a;
        Arrays.fill(bag,1,bag.length,null);
        bag[1]=stick(42);
        bag[2]=stick(0);
        bag[3]=stick(0);
        choose(37,39);
        job=new Batch(p,tool);
        finish();
        check(job.targets.isEmpty(),"data hatch page is separate");
        apply(Request.scan(job.revision,Row.DATA));
        check(job.targets.size()==3 && job.stock.size()==2 && job.stock.get(1).blank,"scan sticks");
        PacketBuffer b=new PacketBuffer(Unpooled.buffer());
        row(37).write(b);
        Row r=Row.read(b);
        b.release();
        check(r.mask==4 && r.occupied==4 && r.max==4 && row(39).max==16,"slot masks");
        check(!job.start(sticks(Request.COPY,37,38)),"source must not be selected");
        Request bad=sticks(Request.TAKE,38);
        bad.changes[POWER.ordinal()]=1;
        check(!job.start(bad),"reject mixed edits");
        check(data(38).getAssemblyLineRecipes().isEmpty(),"prime recipe cache");
        apply(sticks(Request.COPY,38,39));
        check(!data(38).getAssemblyLineRecipes().isEmpty(),"recipe cache updated on insert");
        check(job.changedSticks==2 && stored(37,2,73) && stored(38,2,73) && stored(39,2,73)
            && bag[1]!=null && bag[2]==null && bag[3]==null,"write two blanks, keep master");
        apply(sticks(Request.COPY,38,39));
        check(job.changedSticks==0 && ItemStack.func_77989_b(bag[1],stick(42)),"no overwrite");
        for(int i=2;i<36;i++) bag[i]=new ItemStack(Items.field_151045_i);
        apply(sticks(Request.TAKE,38,39));
        check(job.skipped==2 && stored(38,2,73) && stored(39,2,73),"full bag");
        bag[2]=bag[3]=null;
        apply(sticks(Request.TAKE,38,39));
        check(job.changedSticks==2 && ItemStack.func_77989_b(bag[2],stick(73))
            && ItemStack.func_77989_b(bag[3],stick(73)) && row(38).mask+row(39).mask==0,"return both");
        check(data(38).getAssemblyLineRecipes().isEmpty(),"recipe cache updated on removal");
        check(job.stock.get(1).recipeOutput!=0,"recipe label available");
        apply(swap(2,38,39));
        check(job.changedSticks==2 && stored(38,0,73) && stored(39,0,73),"one per hatch");
        tile(38).setActive(true);
        apply(sticks(Request.TAKE,38));
        check(job.changed==0 && stored(38,0,73),"busy hatch");
        tile(38).setActive(false);
        bag[2]=stick(0);
        apply(Request.scan(job.revision,Row.DATA));
        data(37).getInventoryHandler().setStackInSlot(2,stick(74));
        apply(sticks(Request.COPY,38));
        check(job.changed==0 && bag[2]!=null,"stale template");
        bag[2]=stick(87);
        apply(sticks(Request.COPY,38));
        check(job.changed==0 && ItemStack.func_77989_b(bag[2],stick(87)),"changed supply");
        apply(sticks(Request.FILL,39));
        check(job.changedSticks==2 && stored(39,1,42) && stored(39,2,87),"ordered transfer");
        bag[1]=stick(0);
        apply(Request.scan(job.revision,Row.DATA));
        apply(sticks(Request.COPY,39));
        check(job.changed==0 && stored(39,2,87) && bag[1]!=null,"occupied");
        apply(sticks(Request.COPY,38));
        check(stored(38,2,74) && bag[1]==null,"retry");
        System.out.println("RCLAB batch data sticks OK");
    }

    static void cables() throws Exception {
        int id=0;
        while(!(GregTechAPI.METATILEENTITIES[id] instanceof MTECable)) id++;
        place(40,ENERGY_HATCH_LV);
        place(42,IV4AEnergyHatch);
        place(45,ENERGY_HATCH_LV);
        place(47,ENERGY_HATCH_LV);
        place(50,DYNAMO_HATCH_LV);
        place(53,WIRELESS_HATCH_ENERGY_LV);
        place(57,CHEMICAL_REACTOR_LV);
        for(int x:new int[]{40,42,45,47,50,53,57}) tile(x).setFrontFacing(x==40?EAST:x==45?NORTH:WEST);
        for(int x:new int[]{41,44,46,49,52,54,55,56,59,60}){
            placeId(x,id);
            for(ForgeDirection d:VALID_DIRECTIONS) cable(x).disconnect(d);
        }
        // Initially 45 has two possible cables.
        choose(41,60);
        job=new Batch(p,tool); finish();
        check(!job.cables() && job.targets.stream().noneMatch(t->t.row.kind==Row.CABLE),"separate scans");
        apply(Request.scan(job.revision,Row.CABLE));
        for(int x:new int[]{41,44,46,49,52,54,55,56,59,60}) index(x);
        check(job.cables() && job.targets.size()==10 && job.errors==0,"scan cables");
        for(Target t:job.targets) {
            PacketBuffer buf=new PacketBuffer(Unpooled.buffer());
            t.row.write(buf);
            Row r=Row.read(buf);
            check(buf.readableBytes()==0 && Arrays.equals(t.row.peers,r.peers)
                && Arrays.equals(t.row.values,r.values) && r.connected==t.row.connected,"cable snapshot");
            buf.release();
        }
        check(row(41).get(ENERGY)==(WEST.flag|EAST.flag),"two real inputs");
        check(row(44).wrong==EAST.flag && row(44).get(ALIGN)<0,"ambiguous rotation");
        check(row(49).get(DYNAMO)==EAST.flag && row(52).get(ENERGY)<0,"dynamo, no wireless");
        apply(select(-1,41,44,49,52,55),ENERGY,0);
        check(job.changedFaces==2 && job.changed==1 && !cable(46).isConnectedAtSide(EAST),"only selected inputs");
        apply(select(-1,41),ENERGY,0);
        check(job.changed==0,"idempotent");
        apply(select(-1,41),UNPLUG,0);
        check(job.changedFaces==2 && !cable(41).isConnectedAtSide(WEST),"detach");
        apply(select(-1,41),ENERGY,0);
        apply(select(-1,49),DYNAMO,0);
        check(cable(49).isConnectedAtSide(EAST),"dynamo");
        apply(select(-1,54),OPEN,EAST.ordinal());
        check(!cable(54).isConnectedAtSide(EAST),"unselected peer");
        apply(select(-1,54,55),JOIN,0);
        check(job.changedFaces==1 && cable(54).isConnectedAtSide(EAST) && cable(55).isConnectedAtSide(WEST)
            && !cable(55).isConnectedAtSide(EAST),"pair once");
        apply(select(-1,54,55),CLOSE,EAST.ordinal());
        check(!cable(55).isConnectedAtSide(WEST),"disconnect both");
        apply(select(-1,56),CONSUMER,0);
        check(cable(56).isConnectedAtSide(EAST),"consumer");
        Request stale=select(-1,46);
        w.func_147468_f(47,100,0);
        place(47,ENERGY_HATCH_LV); tile(47).setFrontFacing(WEST);
        apply(stale,ENERGY,0);
        check(job.changed==0,"replaced hatch skipped");
        Request removed=select(-1,46);
        w.func_147468_f(47,100,0);
        apply(removed,OPEN,EAST.ordinal());
        check(job.changed==0 && !cable(46).isConnectedAtSide(EAST),"removed neighbour not opened to air");
        place(47,ENERGY_HATCH_LV);
        tile(47).setFrontFacing(WEST);
        apply(Request.scan(job.revision,Row.CABLE));
        check(row(46).get(ENERGY)==EAST.flag,"prepare shutter");
        gregtech.common.covers.CoverShutter shutter=(gregtech.common.covers.CoverShutter)
            gregtech.api.covers.CoverRegistry.buildCover(gregtech.api.enums.ItemList.Cover_Shutter.get(1),WEST,tile(47));
        shutter.setShutterMode(gregtech.common.covers.modes.ShutterMode.ONLY_OUTPUT);
        tile(47).attachCover(shutter);
        apply(select(-1,46),ENERGY,0);
        check(job.changed==0 && (row(46).blocked&EAST.flag)!=0,"shutter changed after preview");
        tile(47).detachCover(WEST);
        apply(Request.scan(job.revision,Row.CABLE));
        check(row(46).get(ENERGY)==EAST.flag,"uncovered");
        tile(47).setColorization((byte)1);
        ((BaseMetaPipeEntity)w.func_147438_o(46,100,0)).setColorization((byte)2);
        apply(select(-1,46),ENERGY,0);
        check(job.changed==0 && (row(46).blocked&EAST.flag)!=0,"colour mismatch");
        w.func_147468_f(46,100,0);
        apply(Request.scan(job.revision,Row.CABLE));
        check(row(44).get(ALIGN)==EAST.flag,"unique neighbour");
        apply(select(-1,44),ALIGN,0);
        check(tile(45).getFrontFacing()==WEST && cable(44).isConnectedAtSide(EAST),"rotate and connect");
        apply(Request.scan(job.revision,0));
        check(!job.cables() && job.targets.size()==1,"return to machines");
        System.out.println("RCLAB cables OK");
    }
}
