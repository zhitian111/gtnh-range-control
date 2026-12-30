package rangecontrol;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public final class Outline {
    @SubscribeEvent public void draw(RenderWorldLastEvent event) {
        EntityPlayer p = Minecraft.func_71410_x().field_71439_g;
        if (p==null) return;
        ItemStack s = p.func_70694_bm();
        if (s==null || s.func_77973_b()!=RangeControl.tool) return;
        NBTTagCompound tag=RangeControl.data(s);
        if (tag.func_74762_e("dim")!=p.field_71093_bK) return;
        int[] a=tag.func_74759_k("a"), b=tag.func_74759_k("b");
        if (a.length!=3) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(-RenderManager.field_78725_b,-RenderManager.field_78726_c,-RenderManager.field_78723_d);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glLineWidth(2);
            outline(new Box(a,a),0x38edc8);
            if (b.length==3) {
                outline(new Box(b,b),0xffbb4a);
                GL11.glLineWidth(1);
                outline(new Box(a,b),0x76cdff);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
    private void outline(Box b,int color) {
        RenderGlobal.func_147590_a(AxisAlignedBB.func_72330_a(b.x0-.005,b.y0-.005,b.z0-.005,
            b.x1+1.005,b.y1+1.005,b.z1+1.005),color);
    }
}
