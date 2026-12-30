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
    private static final java.util.List<Box> highlights=new java.util.ArrayList<>();
    private static long until;
    private static int dimension;
    static void highlight(java.util.List<Row> rows,java.util.BitSet selected) {
        highlights.clear();
        for(int i=selected.nextSetBit(0);i>=0;i=selected.nextSetBit(i+1)) {
            Row r=rows.get(i);
            int[] point={r.x,r.y,r.z};
            highlights.add(new Box(point,point));
        }
        dimension=Minecraft.func_71410_x().field_71439_g.field_71093_bK;
        until=System.nanoTime()+30_000_000_000L;
    }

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
                Box selection=new Box(a,b);
                outline(selection,0x76cdff);
                if (dimension==p.field_71093_bK && System.nanoTime()<until) {
                    for(Box pos:highlights) if(selection.contains(pos.x0,pos.y0,pos.z0)) outline(pos,0xffaa38);
                }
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
