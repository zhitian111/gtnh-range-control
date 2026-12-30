package rangecontrol;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

final class Box {
    final int x0,y0,z0,x1,y1,z1;
    Box(int[] a, int[] b) {
        x0=Math.min(a[0],b[0]); y0=Math.min(a[1],b[1]); z0=Math.min(a[2],b[2]);
        x1=Math.max(a[0],b[0]); y1=Math.max(a[1],b[1]); z1=Math.max(a[2],b[2]);
    }
    boolean contains(int x,int y,int z) {
        return x>=x0 && x<=x1 && y>=y0 && y<=y1 && z>=z0 && z<=z1;
    }
    boolean matches(EntityPlayer p, int slot) {
        if (p.field_71071_by.field_70461_c!=slot || p.field_70128_L) return false;
        Box b=read(p,p.func_70694_bm());
        return b!=null && x0==b.x0 && y0==b.y0 && z0==b.z0 && x1==b.x1 && y1==b.y1 && z1==b.z1;
    }
    static Box read(EntityPlayer p, ItemStack s) {
        if (s == null || s.func_77973_b()!=RangeControl.tool) return null;
        NBTTagCompound tag = RangeControl.data(s);
        if (tag.func_74762_e("dim") != p.field_71093_bK) return null;
        int[] a=tag.func_74759_k("a"), b=tag.func_74759_k("b");
        if (!near(p,a) || !near(p,b)) return null;
        Box box=new Box(a,b);
        return box.x1-box.x0<128 && box.y1-box.y0<128 && box.z1-box.z0<128 ? box : null;
    }
    private static boolean near(EntityPlayer p,int[] v) {
        return v.length==3 && v[1]>=0 && v[1]<256 && p.func_70092_e(v[0]+.5,v[1]+.5,v[2]+.5)<=192*192;
    }
}
