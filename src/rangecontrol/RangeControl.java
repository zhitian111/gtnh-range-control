package rangecontrol;

import java.util.List;
import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.GuiFactories;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

@Mod(modid="rangecontrol", name="GTNH Range Manipulator", version="1.3.0", acceptedMinecraftVersions="[1.7.10]",
    dependencies="required-after:gregtech;required-after:appliedenergistics2;required-after:modularui2;required-after:serverutilities")
public final class RangeControl {
    public static Tool tool;
    static final org.apache.logging.log4j.Logger LOG=org.apache.logging.log4j.LogManager.getLogger("RangeControl");

    @Mod.EventHandler public void initItem(FMLPreInitializationEvent event) {
        tool = new Tool();
        GameRegistry.registerItem(tool, "controller");
        if (event.getSide().isClient()) MinecraftForge.EVENT_BUS.register(new Outline());
    }

    @Mod.EventHandler public void recipe(FMLInitializationEvent event) {
        GameRegistry.addShapelessRecipe(new ItemStack(tool), Items.field_151132_bS, Items.field_151045_i,
            Items.field_151079_bi, Items.field_151107_aW);
    }

    public static final class Tool extends Item implements IGuiHolder<GuiData> {
        Tool() {
            func_77625_d(1);
            func_77655_b("rangecontrol.controller");
            func_111206_d("rangecontrol:controller");
            func_77637_a(CreativeTabs.field_78040_i);
        }

        // Forge calls this before block activation. Let the client send its normal use packet.
        public boolean onItemUseFirst(ItemStack s, EntityPlayer p, World w, int x, int y, int z,
                                      int side, float hx, float hy, float hz) {
            if (w.field_72995_K) return false;
            if (p.func_70093_af()) return open(p, s);
            NBTTagCompound tag = data(s);
            int dim = w.field_73011_w.field_76574_g;
            int[] a = tag.func_74759_k("a");
            boolean first = dim != tag.func_74762_e("dim") || a.length != 3 || tag.func_74764_b("b");
            if (first) tag.func_82580_o("b");
            tag.func_74768_a("dim", dim);
            tag.func_74783_a(first ? "a" : "b", new int[]{x,y,z});
            attach(s, tag);
            tell(p, (first ? "A " : "B ") + x + ", " + y + ", " + z +
                (first ? "  §7再右键选择 B" : "  §7右键空气打开列表"));
            return true;
        }

        @Override public boolean func_77648_a(ItemStack s, EntityPlayer p, World w, int x, int y, int z,
                                               int side, float hx, float hy, float hz) {
            return true;
        }

        @Override public ItemStack func_77659_a(ItemStack s, World w, EntityPlayer p) {
            if (!w.field_72995_K) {
                if (p.func_70093_af()) {
                    attach(s, new NBTTagCompound());
                    tell(p, "已清空选区");
                } else open(p, s);
            }
            return s;
        }

        private boolean open(EntityPlayer p, ItemStack s) {
            if (Box.read(p, s) == null) tell(p, "请在当前维度选取 A、B，每边最多 128 格，距两点均不超过 192 格");
            else GuiFactories.item().open(p);
            return true;
        }

        @Override @SideOnly(Side.CLIENT)
        @SuppressWarnings("unchecked")
        public void func_77624_a(ItemStack s, EntityPlayer p, List lines, boolean advanced) {
            lines.add("§b右键方块 §7选 A、B，再次选择重设范围");
            lines.add("§b右键空气 / 潜行右键方块 §7打开设备列表");
            lines.add("§b潜行右键空气 §7清空选区");
            lines.add("§b箱子页 §7用背包元件批量更换 ME 箱子存储元件");
            NBTTagCompound tag = data(s);
            for (String key : new String[]{"a","b"}) {
                int[] v = tag.func_74759_k(key);
                if (v.length == 3) lines.add("§e" + key.toUpperCase() + " §7维度 " + tag.func_74762_e("dim") +
                    "  " + v[0] + ", " + v[1] + ", " + v[2]);
            }
        }

        @Override public ModularPanel buildUI(GuiData data, PanelSyncManager sync, UISettings settings) {
            EntityPlayer p = data.getPlayer();
            ItemStack held = data.getMainHandItem();
            // Vanilla replaces the held stack with a copy after processing a use packet.
            Box original=Box.read(p,held);
            int slot=p.field_71071_by.field_70461_c;
            settings.canInteractWith(user -> original!=null && original.matches(user,slot));
            Session session = new Session(p, held);
            sync.syncValue("range", session);
            ModularPanel panel = ModularPanel.defaultPanel("rangecontrol", 316, 232);
            if (data.isClient()) new Dashboard(session).fill(panel);
            return panel;
        }
    }

    static void tell(EntityPlayer p, String text) {
        p.func_145747_a(new ChatComponentText("§b[范围操纵者] §f" + text));
    }
    static NBTTagCompound data(ItemStack s) {
        return s.func_77978_p() == null ? new NBTTagCompound() : s.func_77978_p().func_74775_l("range");
    }
    private static void attach(ItemStack s, NBTTagCompound tag) {
        if (s.func_77978_p() == null) s.func_77982_d(new NBTTagCompound());
        s.func_77978_p().func_74782_a("range", tag);
    }
}
