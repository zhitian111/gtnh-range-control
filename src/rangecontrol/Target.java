package rangecontrol;

import gregtech.api.enums.VoidingMode;
import gregtech.api.interfaces.IMEConnectable;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.*;
import gregtech.api.metatileentity.implementations.MTECable;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.util.shutdown.ShutDownReasonRegistry;
import gregtech.common.tileentities.machines.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.item.ItemStack;
import appeng.tile.storage.TileChest;
import serverutils.data.ClaimedChunks;
import static rangecontrol.Option.*;

final class Target {
    final CommonBaseMetaTileEntity tile;
    final TileChest chest;
    ItemStack originalCell;
    CableLinks links;
    StickSlots sticks;
    final IMetaTileEntity machine;
    final Row row=new Row();

    Target(TileChest t) {
        tile=null; machine=null; chest=t;
        row.x=t.field_145851_c; row.y=t.field_145848_d; row.z=t.field_145849_e;
        row.kind=Row.CHEST;
    }

    Target(CommonBaseMetaTileEntity t) {
        chest=null;
        tile=t;
        machine=t.getMetaTileEntity();
        row.x=t.field_145851_c; row.y=t.field_145848_d; row.z=t.field_145849_e;
        row.meta=t.getMetaTileID();
        row.kind=machine!=null && machine.getClass()==gregtech.api.metatileentity.implementations.MTEHatchDataAccess.class ? Row.DATA :
                 machine instanceof MTECable ? Row.CABLE :
                 machine instanceof MTEMultiBlockBase ? Row.MULTI :
                 machine instanceof IMEConnectable ? Row.ME :
                 machine instanceof MTEBasicMachine ? Row.SINGLE : 0;
    }

    boolean valid(EntityPlayer p,Box box) {
        int x=row.x,y=row.y,z=row.z;
        World w=p.field_70170_p;
        if (row.kind==0 || box==null || !box.contains(x,y,z) ||
            !w.func_72863_F().func_73149_a(x>>4,z>>4)) return false;
        if (chest!=null) return w.func_147438_o(x,y,z)==chest && !chest.func_145837_r()
            && editable(p,chest,1) && CellSupply.permitted(chest,p);
        if (w.func_147438_o(x,y,z)!=tile ||
            tile.func_145837_r() || tile.getMetaTileEntity()!=machine || tile.getMetaTileID()!=row.meta ||
            !tile.canAccessData()) return false;
        return accessible(p,tile,1);
    }

    static boolean accessible(EntityPlayer p,CommonBaseMetaTileEntity tile,int side) {
        if (tile.func_145837_r() || !tile.canAccessData() || !tile.getMetaTileEntity().isAccessAllowed(p)) return false;
        if (tile instanceof BaseMetaTileEntity && ((BaseMetaTileEntity)tile).privateAccess() && !(tile.getOwnerUuid()!=null ?
            tile.getOwnerUuid().equals(p.func_110124_au()) : p.func_70005_c_().equals(tile.getOwnerName()))) return false;
        return editable(p,tile,side);
    }

    private static boolean editable(EntityPlayer p,TileEntity tile,int side) {
        World w=p.field_70170_p;
        int x=tile.field_145851_c,y=tile.field_145848_d,z=tile.field_145849_e;
        return w.func_72962_a(p,x,y,z) && p.func_82247_a(x,y,z,side,p.func_70694_bm()) &&
            !MinecraftServer.func_71276_C().func_96290_a(w,x,y,z,p) &&
            !ClaimedChunks.blockBlockInteractions(p,x,y,z,0) && !ClaimedChunks.blockItemUse(p,x,y,z);
    }

    void inspect(Row r) throws IllegalAccessException {
        BaseMetaTileEntity tile=(BaseMetaTileEntity)this.tile;
        if (machine instanceof MTEMultiBlockBase) {
            MTEMultiBlockBase m=(MTEMultiBlockBase)machine;
            r.put(POWER,m.isAllowedToWork());
            r.put(MUTE,m.isMuffled());
            if (m.supportsBatchMode()) r.put(BATCH,m.isBatchModeEnabled());
            if (m.supportsInputSeparation()) r.put(SPLIT,m.isInputSeparationEnabled());
            if (m.supportsSingleRecipeLocking()) r.put(LOCK,m.isRecipeLockingEnabled());
            if (m.supportsVoidProtection()) {
                r.put(VOID,m.getVoidingMode().ordinal());
                for (VoidingMode v:m.getAllowedVoidingModes()) r.mask|=1<<v.ordinal();
            }
            if (m.supportsMachineModeSwitch()) {
                r.put(MODE,m.getMachineMode());
                r.mode=m.getMachineModeName()+" #"+m.getMachineMode();
            }
            if (m.supportsPowerPanel()) {
                r.max=m.getMaxParallelRecipes();
                if (r.max>1) r.put(PARALLEL,m.isAlwaysMaxParallel()?0:m.getPowerPanelMaxParallel());
            }
            r.put(CHECK,0);
        } else if (machine instanceof IMEConnectable) {
            r.put(SIDES,((IMEConnectable)machine).connectsToAllSides());
            Inputs in=Inputs.forMachine(machine);
            if (in!=null) in.inspect(machine,r);
            if (machine instanceof MTEHatchCraftingInputME && Inputs.DISABLE_OPT!=null)
                r.put(OPTIMIZE,((MTEHatchCraftingInputME)machine).allowsPatternOptimization());
            if (machine instanceof MTEHatchOutputBusME) r.put(CELL,((MTEHatchOutputBusME)machine).isLocked());
            if (machine instanceof MTEHatchOutputME) r.put(CELL,((MTEHatchOutputME)machine).isFluidLocked());
        } else r.put(POWER,tile.isAllowedToWork());
    }

    boolean apply(int[] changes,Target source) throws ReflectiveOperationException {
        Row now=new Row(), template=null;
        inspect(now);
        if (source!=null && source!=this) {
            template=new Row();
            source.inspect(template);
        }
        boolean changed=false;
        for (Option o:ALL) {
            int n=changes[o.ordinal()];
            if (!row.can(o,n,source==null?null:source.row) || !now.can(o,n,template)) continue;
            if (o==MODE && row.get(o)!=now.get(o)) continue;
            if (o==CHECK && ((MTEMultiBlockBase)machine).getStructureUpdateTime()>-20) continue;
            if (o!=CHECK && o!=MODE && !o.template() && n==now.get(o)) continue;
            set(o,n,source);
            tile.func_70296_d();
            changed=true;
        }
        if (changed) tile.func_145831_w().func_147471_g(row.x,row.y,row.z);
        return changed;
    }

    private void set(Option o,int n,Target source) throws ReflectiveOperationException {
        BaseMetaTileEntity tile=(BaseMetaTileEntity)this.tile;
        boolean on=n==1;
        if (machine instanceof MTEMultiBlockBase) {
            MTEMultiBlockBase m=(MTEMultiBlockBase)machine;
            switch (o) {
                case POWER:
                    if (on) m.enableWorking();
                    else if (m.maxProgresstime()>0) m.disableWorking();
                    else m.stopMachine(ShutDownReasonRegistry.NONE);
                    break;
                case BATCH: m.setBatchMode(on); break;
                case SPLIT: m.setInputSeparation(on); break;
                case LOCK: m.setRecipeLocking(on); break;
                case VOID: m.setVoidingMode(VoidingMode.values()[n]); break;
                case MUTE: m.setMuffled(on); break;
                case MODE: m.onMachineModeSwitchClick(); m.setMachineMode(m.nextMachineMode()); break;
                case CHECK: m.setStructureUpdateTime(1); break;
                case PARALLEL:
                    m.setAlwaysMaxParallel(n==0);
                    m.setPowerPanelMaxParallel(n==0?m.getMaxParallelRecipes():n);
                    break;
                default: throw new IllegalArgumentException(o.name);
            }
        } else if (o==POWER) {
            if (on) tile.enableWorking(); else tile.disableWorking();
        } else if (o==SIDES) ((IMEConnectable)machine).setConnectsToAllSides(on);
        else if (o==OPTIMIZE) Inputs.DISABLE_OPT.setBoolean(machine,!on);
        else Inputs.forMachine(machine).set(machine,o,n,source==null?null:source.machine);
    }
}
