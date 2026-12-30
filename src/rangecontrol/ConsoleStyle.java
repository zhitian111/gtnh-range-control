package rangecontrol;

import com.cleanroommc.modularui.drawable.GuiDraw;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

@SideOnly(Side.CLIENT)
final class ConsoleStyle {
    static final int BASE=0xff101923, FRAME=0xff456075, WELL=0xff0b121b,
        CARD=0xff1c2b3a, RAISED=0xff263b4e, HOVER=0xff344d60,
        LINE=0xff304453, TEXT=0xfff0f6fb, SOFT=0xffadc3d6, MUTED=0xff8ba5bc,
        MINT=0xff5ee3c6, ACTIVE=0xff163f43, DARK=0xff092c31, GOLD=0xffffbf69,
        BLUE=0xff8bc6ff, LILAC=0xffc3affe;

    static void rect(int x,int y,int w,int h,int color) { GuiDraw.drawRect(x,y,w,h,color); }
    static void box(int x,int y,int w,int h,int rim,int fill) {
        rect(x,y,w,h,rim);
        rect(x+1,y+1,w-2,h-2,fill);
    }
    static int width(String s) {
        return Minecraft.func_71410_x().field_71466_p.func_78256_a(s);
    }
    static void text(String s,int x,int y,int color) {
        if (!s.isEmpty()) GuiDraw.drawText(s,x,y,1,color,false);
    }
    static void center(String s,int x,int y,int w,int color) {
        text(s,x+(w-width(s))/2,y,color);
    }
    static void right(String s,int x,int y,int color) { text(s,x-width(s),y,color); }
    static String fit(String s,int max) {
        if (width(s)<=max) return s;
        return Minecraft.func_71410_x().field_71466_p.func_78269_a(s,Math.max(0,max-width("..")))+"..";
    }
    static void check(int x,int y,boolean full,boolean partial) {
        box(x,y,10,10,full||partial?MINT:0xff668298,full?MINT:WELL);
        if (partial) rect(x+2,y+4,6,2,MINT);
        else if (full) {
            for(int i=0;i<3;i++) rect(x+2+i,y+4+i,1,2,DARK);
            for(int i=0;i<4;i++) rect(x+4+i,y+6-i,1,2,DARK);
        }
    }
    static void chevron(int x,int y,boolean back,int col) {
        for(int i=0;i<7;i++) rect(x+(back?1:-1)*(Math.abs(3-i)-1),y+i,2,1,col);
    }
    static void logo(int x,int y) {
        for(int a:new int[]{0,1}) for(int b:new int[]{0,1}) {
            rect(x+10*a,y+13*b,4,1,MINT);
            rect(x+13*a,y+10*b,1,4,MINT);
        }
        rect(x+3,y+3,8,8,0xff256068);
        rect(x+3,y+3,8,3,MINT);
        rect(x+3,y+6,4,5,0xff37ae9f);
    }
    static void sliders(int x,int y,int color) {
        for(int i=0;i<3;i++) {
            rect(x,y+4*i,12,1,color);
            rect(x+(i==1?7:2),y+4*i-1,3,3,color);
        }
    }
    private ConsoleStyle() {}
}
