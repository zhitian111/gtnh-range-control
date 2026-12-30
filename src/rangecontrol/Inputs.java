package rangecontrol;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.common.tileentities.machines.*;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import static rangecontrol.Option.*;

// GT 5.09.51.482 exposes these settings only through GUI callbacks. Keep the
// version-specific field names here. A missing binding disables that adapter.
final class Inputs {
    static final Inputs BUS=bind(MTEHatchInputBusME.class,true);
    static final Inputs HATCH=bind(MTEHatchInputME.class,false);
    static final Field DISABLE_OPT=field(MTEHatchCraftingInputME.class,"disablePatternOptimization");
    final Field capable,auto,min,interval,processing,fluids;
    final Method toggle;
    final boolean bus;

    static Inputs forMachine(IMetaTileEntity m) {
        if (m instanceof MTEHatchInputBusME) return BUS;
        if (m instanceof MTEHatchInputME) return HATCH;
        return null;
    }
    private static Field field(Class<?> type,String name) {
        try {
            Field f=type.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            RangeControl.LOG.warn("Missing ME setting "+name,e);
            return null;
        }
    }
    private static Inputs bind(Class<?> type,boolean bus) {
        try {
            return new Inputs(type,bus);
        } catch (ReflectiveOperationException e) {
            RangeControl.LOG.warn("Cannot bind "+type,e);
            return null;
        }
    }
    private Inputs(Class<?> type,boolean bus) throws ReflectiveOperationException {
        this.bus=bus;
        capable=field(type,"autoPullAvailable");
        auto=field(type,bus?"autoPullItemList":"autoPullFluidList");
        min=field(type,bus?"minAutoPullStackSize":"minAutoPullAmount");
        interval=field(type,"autoPullRefreshTime");
        processing=field(type,"processingRecipe");
        fluids=bus?null:field(type,"storedFluids");
        if (capable==null || auto==null || min==null || interval==null ||
                processing==null || (!bus && fluids==null)) throw new NoSuchFieldException();
        toggle=type.getDeclaredMethod(bus?"setAutoPullItemList":"setAutoPullFluidList",boolean.class);
        toggle.setAccessible(true);
    }
    void inspect(Object m, Row row) throws IllegalAccessException {
        if (processing.getBoolean(m)) return;
        if (capable.getBoolean(m)) {
            row.put(AUTO,auto.getBoolean(m));
            row.put(bus?ITEM_MIN:FLUID_MIN,min.getInt(m));
            row.put(INTERVAL,interval.getInt(m));
            row.put(FAST,((ISmartInputHatch)m).doFastRecipeCheck());
        }
        if (!auto.getBoolean(m)) row.put(FILTER,bus?1:2);
        if (bus) row.put(CIRCUIT,1);
    }
    void set(Object m,Option o,int v,Object source) throws ReflectiveOperationException {
        switch (o) {
            case AUTO: toggle.invoke(m,v==1); break;
            case ITEM_MIN: case FLUID_MIN: min.setInt(m,v); break;
            case INTERVAL: interval.setInt(m,v); break;
            case FAST:
                if (bus) ((MTEHatchInputBusME)m).setRecipeCheck(v==1);
                else ((MTEHatchInputME)m).setRecipeCheck(v==1);
                break;
            case CIRCUIT:
                MTEHatchInputBusME from=(MTEHatchInputBusME)source, to=(MTEHatchInputBusME)m;
                to.func_70299_a(to.getCircuitSlot(),copy(from.mInventory[from.getCircuitSlot()]));
                break;
            case FILTER:
                // GT's data stick also changes color, sides and auto-pull. Copy
                // only the 16 ghost slots, never shadows, stock or pattern slots.
                if (bus) {
                    ItemStack[] src=((MTEHatchInputBusME)source).mInventory;
                    ItemStack[] dst=((MTEHatchInputBusME)m).mInventory;
                    for(int i=0;i<16;i++) dst[i]=copy(src[i]);
                } else {
                    FluidStack[] src=(FluidStack[])fluids.get(source), dst=(FluidStack[])fluids.get(m);
                    for(int i=0;i<16;i++) dst[i]=src[i]==null?null:src[i].copy();
                }
                break;
            default: throw new IllegalArgumentException(o.name);
        }
    }
    private static ItemStack copy(ItemStack s) { return s==null?null:s.func_77946_l(); }
}
