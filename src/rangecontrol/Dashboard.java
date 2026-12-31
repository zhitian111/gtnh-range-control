package rangecontrol;

import java.util.*;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.viewport.GuiContext;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.implementations.MTECable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.item.ItemStack;
import static rangecontrol.ConsoleStyle.*;
import static rangecontrol.Option.*;

@SideOnly(Side.CLIENT)
final class Dashboard {
    private static final String[] KINDS={"机器","多块","单块","ME舱","线缆","箱子","闪存"};
    private static final String[] FILTERS={"全部线缆","待接能源","朝向不符","连接受阻","已接能源"};
    private int cableFilter,cell=-1;
    private boolean emptyOnly;
    private static final int TOP=68, STEP=25;
    private final Session session;
    private final List<Row> rows;
    private final DeviceList devices=new DeviceList();
    private final Map<Integer,ItemDrawable> icons=new HashMap<>();
    private final Map<Integer,String> types=new HashMap<>();
    private final List<Option> options=new ArrayList<>();
    private final List<String> names=new ArrayList<>();
    private final BitSet selected=new BitSet();
    private final int[] draft=new int[ALL.length];
    private final TextFieldWidget search=new TextFieldWidget(), number=new TextFieldWidget();
    private ModularPanel panel;
    private final int w,h,left,right,rx,perPage,perSettings,nav,statusX;
    private int page,settingsPage,kind,source=-1;
    private boolean preview;
    private String hint="",query="";

    Dashboard(Session s) {
        session=s;
        rows=s.rows;
        Arrays.fill(draft,-1);
        s.refresh=this::reload;
        Minecraft mc=Minecraft.func_71410_x();
        ScaledResolution res=new ScaledResolution(mc,mc.field_71443_c,mc.field_71440_d);
        w=Math.max(312,Math.min(428,res.func_78326_a()-10));
        perPage=Math.max(5,Math.min(8,(res.func_78328_b()-116)/STEP));
        perSettings=perPage*STEP/18;
        nav=TOP+perPage*STEP;
        h=nav+42;
        // Leave room for NEI's two bottom-left controls on small displays.
        statusX=(res.func_78328_b()-h)/2>=22 ? 9 : Math.max(9,48-(res.func_78326_a()-w)/2);
        right=Math.max(132,w*39/100);
        rx=w-8-right;
        left=rx-17;
    }

    void fill(ModularPanel p) {
        panel=p;
        p.size(w,h);
        p.background((ctx,x,y,width,height,theme)->drawPanel());
        action(w-51,5,43,15,()->"刷新",()->"重新扫描并清空选择",b->
            session.submit(Request.scan(session.revision,session.page)));
        for (int i=0;i<KINDS.length;i++) {
            final int k=i;
            int start=left*k/KINDS.length, end=left*(k+1)/KINDS.length;
            button(8+start,26,end-start-1,16,(x,y,bw,bh,over)->{
                rect(x,y,bw,bh,over?HOVER:kind==k?ACTIVE:CARD);
                if(kind==k) rect(x,y+bh-2,bw,2,MINT);
                center(KINDS[k],x,y+4,bw,kind==k?MINT:SOFT);
            },()->"显示"+KINDS[k]+"，清空原选择",b->{
                if(kind==k) return;
                kind=k;
                int target=k>=Row.CABLE?k:0;
                if (target!=session.page) {
                    emptyOnly=false;
                    cableFilter=0;
                    query="";
                    search.setText("");
                    session.submit(Request.scan(session.revision,target));
                } else filter();
            });
        }
        int sw=left-103;
        field(search,8,45,sw,48,sw>78?"名称 / 坐标":"搜索");
        action(9+sw,45,25,20,()->"查找",()->"按名称、GT 编号或坐标查找，留空恢复",b->{
            query=search.getText().trim().toLowerCase(Locale.ROOT);filter();
        });
        String[] sel={"全选","反选","清空"};
        for(int i=0;i<3;i++) {
            final int n=i;
            action(8+left-75+i*25,45,24,20,()->sel[n],()->sel[n]+"所有匹配设备，包含其他页和折叠组",b->{
                if(n==0) selected.or(devices.matches);
                else if(n==1) selected.xor(devices.matches);
                else selected.clear();
                reset();
            });
        }
        action(w-41,26,33,16,()->"重置",()->"清除未提交的设置",b->reset());
        action(rx,45,62,20,()->source<0?"ME 取样":"模板 #"+(source+1),
            ()->source<0 || session.busy?"先单选一台 ME 输入舱或总线":names.get(source)+" "+rows.get(source).coords()+"，点击取消",b->sample()).setEnabledIf(btn->session.page==0);
        field(number,rx+65,45,right-65,10,"设定值");
        number.setEnabledIf(btn->session.page==0);
        action(rx,45,62,20,()->FILTERS[cableFilter],()->"切换连接状态筛选，右键反向切换",b->{
            cableFilter=Math.floorMod(cableFilter+(b==0?1:-1),FILTERS.length);
            filter();
        }).setEnabledIf(btn->session.cables());
        action(rx+65,45,right-65,20,()->"高亮选中",()->"关闭界面后手持范围操纵者，显示选中线缆 30 秒",b->{
            Outline.highlight(rows,selected);
            hint=selected.isEmpty()?"已清除高亮":"已高亮 "+selected.cardinality()+" 根，关闭界面查看";
        }).setEnabledIf(btn->session.cables());
        action(rx,45,62,20,()->emptyOnly?"只装空箱":"更换已有",()->"切换已有元件和空槽，清空选择",b->{
            emptyOnly=!emptyOnly;
            filter();
        }).setEnabledIf(btn->session.chests());
        action(rx+65,45,right-65,20,()->"背包元件",()->"右侧按元件数据分组，悬停查看来源格。点击重扫背包和箱子",
            b->session.submit(Request.scan(session.revision,Row.CHEST))).setEnabledIf(btn->session.chests());
        action(rx,45,62,20,()->source<0?"数据取样":"模板 #"+(source+1),
            ()->source<0 || session.busy?"单选一个有闪存的仓取样，再选择目标仓":rows.get(source).coords()+"，点击取消取样",
            b->sample()).setEnabledIf(btn->session.data());
        action(rx+65,45,right-65,20,()->"背包闪存",()->"刷新数据仓和背包，清空选择与模板",
            b->session.submit(Request.scan(session.revision,Row.DATA))).setEnabledIf(btn->session.data());
        for(int i=0;i<perPage;i++) addDevice(i);
        for(int i=0;i<perSettings;i++) {
            final int slot=i;
            addCell(slot);
            addStick(slot);
            button(rx,TOP+18*i,right,17,(x,y,bw,bh,over)->drawOption(slot,over),()->settingTip(slot),b->edit(slot,b))
                .onMouseScrolled((dir,amount)->turn(true,dir.isUp()?-1:1))
                .setEnabledIf(btn->option(slot)!=null);
        }
        pager(8,left,false);
        pager(rx,right,true);
        button(w-84,h-22,76,17,(x,y,bw,bh,over)->{
            boolean armed=!session.busy && edits()>0;
            rect(x,y,bw,bh,armed?(over?TEXT:preview?GOLD:MINT):RAISED);
            center(preview?"确认应用":"预览更改",x,y+4,bw,armed?DARK:SOFT);
        },()->preview?"只写入右侧列出的设置":"检查影响范围和更改项",b->submit());
        if (!session.busy) reload();
    }

    private void drawPanel() {
        box(0,0,w,h,0xff060d14,FRAME);
        rect(2,2,w-4,h-4,BASE);
        GuiDraw.drawHorizontalGradientRect(2,2,w-4,21,0xff183942,0xff19293c);
        rect(2,2,2,21,MINT);
        logo(9,6);
        text("范围操纵者",30,8,TEXT);
        int n=devices.matches.cardinality();
        if(!session.busy) {
            text(devices.groups.size()+" 种  /  "+n+(session.cables()?" 根":" 台"),88,8,SOFT);
            right("已选 "+selected.cardinality()+" / "+n,w-60,8,MINT);
        }
        rect(rx-5,26,1,nav-10,LINE);
        sliders(rx+3,30,preview?GOLD:MINT);
        text(preview?"核对更改":session.data()?"闪存管理":session.chests()?"新元件":session.cables()?"线缆管理":"设备设置",rx+20,30,TEXT);
        if(!options.isEmpty()) text(""+options.size(),rx+62,30,SOFT);
        rect(8,TOP,left,nav-TOP-1,WELL);
        rect(rx,TOP,right,nav-TOP-1,WELL);
        int mid=(TOP+nav)/2;
        if(session.busy || n==0) center(session.busy?"正在同步…":session.chests()?(emptyOnly?"没有匹配的空箱":"没有已装元件的箱子"):session.cables()?"没有匹配的线缆":"没有匹配的设备",8,mid-5,left,MUTED);
        if(!session.busy && selected.isEmpty()) {
            int x=rx+right/2;
            box(x-13,mid-48,26,25,LINE,CARD);
            sliders(x-6,mid-40,MINT);
            center(session.data()?"选仓操作或单选取样":session.chests()?"选择箱子后挑选新元件":"选择设备后配置",rx,mid-14,right,TEXT);
            center("左键勾选    右键单选",rx,mid+5,right,SOFT);
            center("点击组名可整组选择",rx,mid+20,right,SOFT);
            center("箭头展开或收起坐标",rx,mid+35,right,MUTED);
        }
        if(!session.busy && session.data() && preview) stickPreview();
        if(!session.busy && session.chests() && !selected.isEmpty()) {
            if(session.stock.isEmpty()) {
                center("背包里没有存储元件",rx,mid-10,right,GOLD);
                center("补货后点击刷新",rx,mid+6,right,SOFT);
            } else if(preview) {
                int amount=selected.cardinality();
                center((emptyOnly?"装入空箱 ":"更换元件 ")+amount+" 个",rx,TOP+34,right,MINT);
                center("背包提供 "+amount+" 枚",rx,TOP+52,right,SOFT);
                if(!emptyOnly) {
                    center("退回旧元件 "+amount+" 枚",rx,TOP+72,right,GOLD);
                    center("内容保留在旧元件内",rx,TOP+89,right,GOLD);
                }
                center("悬停元件查看背包位置",rx,TOP+108,right,MUTED);
            }
        }
        if(!session.busy && session.cables() && !selected.isEmpty() && (preview || options.isEmpty())) {
            int needed=0,wrong=0,blocked=0,linked=0;
            for(int i=selected.nextSetBit(0);i>=0;i=selected.nextSetBit(i+1)) {
                Row r=rows.get(i);
                needed+=Integer.bitCount(Math.max(0,r.get(ENERGY)));
                wrong+=Integer.bitCount(r.wrong);
                blocked+=Integer.bitCount(r.blocked);
                linked+=Integer.bitCount(r.connected&r.energyFaces);
            }
            center("能源仓   待接 "+needed+"   已接 "+linked,rx,TOP+30,right,MINT);
            center("朝向不符 "+wrong+"   受阻 "+blocked,rx,TOP+46,right,SOFT);
            if(preview) {
                Option op=options.get(0);
                center("将修改 "+count(op,draft[op.ordinal()])+" 处",rx,TOP+67,right,GOLD);
                center(op==ALIGN?"将旋转能源仓并接线":op==CLOSE||op==UNPLUG?"将断开连接":"请核对实际电压和载流量",rx,TOP+84,right,GOLD);
                center("悬停左侧查看方向",rx,TOP+101,right,MUTED);
            } else center("当前选择无可用操作",rx,TOP+72,right,MUTED);
        }
        rect(2,h-26,w-4,1,LINE);
        String msg=session.busy || hint.isEmpty()?session.status:hint;
        int space=w-statusX-91;
        if (width(msg)>space && msg.contains("已改")) msg=msg.substring(msg.indexOf("已改"));
        text(fit(msg,space),statusX,h-18,preview?GOLD:hint.isEmpty()?SOFT:MINT);
    }
    private int edits() {
        if(session.data()) return cell!=-1 && !selected.isEmpty()?1:0;
        if(session.chests()) return cell>=0 && !selected.isEmpty()?1:0;
        int n=0;
        for(int v:draft) if(v>=0)n++;
        return n;
    }
    private void field(TextFieldWidget field,int x,int y,int width,int max,String hintText) {
        // This ModularUI2 text field adds four pixels to the requested height.
        field.pos(x,y).size(width,16).setMaxLength(max).setTextColor(TEXT).hintText(hintText).hintColor(MUTED);
        field.background((ctx,a,b,c,d,t)->box(a,b,c,d,LINE,WELL));
        panel.child(field);
    }
    private interface Paint { void render(int x,int y,int w,int h,boolean over); }
    private ButtonWidget<?> button(int x,int y,int width,int height,Paint paint,Supplier<String> tip,IntConsumer click) {
        ButtonWidget<?> btn=new ButtonWidget<>();
        btn.pos(x,y).size(width,height);
        btn.background((c,a,b,d,e,t)->paint.render(a,b,d,e,false));
        btn.hoverBackground((c,a,b,d,e,t)->paint.render(a,b,d,e,true));
        btn.addTooltipLine(IKey.dynamic(tip)).tooltipAutoUpdate(true).tooltipShowUpTimer(14);
        btn.onMousePressed(b->{ if(!session.busy && (b==0 || b==1)) click.accept(b); return true; });
        panel.child(btn);
        return btn;
    }
    private ButtonWidget<?> action(int x,int y,int width,int height,Supplier<String> label,Supplier<String> tip,IntConsumer click) {
        return button(x,y,width,height,(a,b,d,e,over)->{
            rect(a,b,d,e,over?HOVER:RAISED);
            center(label.get(),a,b+(e-8)/2,d,over?TEXT:0xffd5e5f3);
        },tip,click);
    }
    private void pager(int x,int width,boolean settings) {
        for(int side:new int[]{-1,1}) {
            button(x+(side<0?0:width-23),nav+1,23,14,(a,b,d,e,over)->{
                rect(a,b,d,e,over?HOVER:CARD);
                chevron(a+10,b+3,side<0,pages(settings)>1?MINT:MUTED);
            },()->side<0?"上一页":"下一页",b->turn(settings,side));
        }
        panel.child(new Widget<>().pos(x+23,nav+1).size(width-46,14)
            .overlay((c,a,b,d,e,t)->center((settings?"设置  ":"设备  ")+((settings?settingsPage:page)+1)+" / "+pages(settings),a,b+3,d,SOFT)));
    }
    private int pages(boolean settings) {
        int size=settings?perSettings:perPage;
        int n=settings?options.size():devices.entries.size();
        if(settings && session.chests() && !preview && !selected.isEmpty()) n=session.stock.size();
        if(settings && session.data() && !preview && !selected.isEmpty()) n=session.stock.size()+(source>=0?3:2);
        return Math.max(1,(n+size-1)/size);
    }
    private boolean turn(boolean settings,int step) {
        if (!session.busy) {
            if (settings) settingsPage=Math.floorMod(settingsPage+step,pages(true));
            else page=Math.floorMod(page+step,pages(false));
        }
        return true;
    }

    private void reload() {
        if(session.page!=0) kind=session.page;
        else if(kind>=Row.CABLE) kind=0;
        names.clear(); types.clear(); icons.clear();
        for(CellSupply group:session.stock) {
            if(session.chests()) cellType(group.type);
            else if(group.recipeOutput!=0) cellType(group.recipeOutput);
        }
        for (Row r:rows) {
            if(r.kind==Row.CHEST) cellType(r.meta);
            if (!types.containsKey(r.meta)) {
                String type="GT "+r.meta;
                if (r.meta>=0 && r.meta<GregTechAPI.METATILEENTITIES.length && GregTechAPI.METATILEENTITIES[r.meta]!=null) {
                    ItemStack stack=new ItemStack(GregTechAPI.sBlockMachines,1,r.meta);
                    type=r.kind==Row.CABLE?stack.func_82833_r():GregTechAPI.METATILEENTITIES[r.meta].getLocalName();
                    icons.put(r.meta,new ItemDrawable(stack));
                }
                types.put(r.meta,type.replaceAll("§.",""));
            }
            String type=types.get(r.meta);
            names.add((r.name.isEmpty()?type:r.name+" / "+type).replaceAll("§.",""));
        }
        source=-1;
        filter();
    }
    private void filter() {
        page=0;
        devices.filter(rows,i->{
            Row r=rows.get(i);
            if (session.cables() && !matchesCable(r)) return false;
            if (session.chests() && (r.meta==0)!=emptyOnly) return false;
            return i!=source && (kind==0 || kind==r.kind) &&
                (names.get(i)+" "+r.coords()+" "+r.meta+" #"+(i+1)).toLowerCase(Locale.ROOT).contains(query);
        });
        selected.clear(); reset();
    }
    private boolean matchesCable(Row r) {
        switch(cableFilter) {
            case 1:return r.get(ENERGY)>0;
            case 2:return r.wrong!=0;
            case 3:return r.blocked!=0;
            case 4:return (r.connected&r.energyFaces)!=0;
            default:return true;
        }
    }
    private void reset() {
        hint=""; cell=-1; preview=false; settingsPage=0; options.clear();
        Arrays.fill(draft,-1);
        for (Option o:ALL) if (count(o,-1)>0) options.add(o);
    }
    private DeviceList.Entry entry(int slot) {
        int i=page*perPage+slot;
        return session.busy || i>=devices.entries.size()?null:devices.entries.get(i);
    }
    private Option option(int slot) {
        int i=settingsPage*perSettings+slot;
        return session.busy || i>=options.size()?null:options.get(i);
    }
    private void addDevice(int slot) {
        int y=TOP+slot*STEP;
        ButtonWidget<?> row=button(8,y,left,STEP-1,(a,b,d,e,over)->drawRow(slot,over),
            ()->deviceTip(slot),b->pick(slot,b));
        row.overlay((ctx,a,b,d,e,t)->drawIcon(ctx,slot));
        row.onMouseScrolled((dir,amt)->turn(false,dir.isUp()?-1:1)).setEnabledIf(btn->entry(slot)!=null);
        button(8+left-23,y,23,STEP-1,(a,b,d,e,over)->{
            DeviceList.Entry en=entry(slot);
            if(en==null || !en.header()) return;
            rect(a,b,d,e,over?HOVER:RAISED);
            boolean closed=devices.folded(en.group);
            for(int i=0;i<7;i++) rect(8+i,11+(closed?1:-1)*(3-Math.abs(i-3)),1,2,MINT);
        },()->"展开或折叠同型号设备，不改变选择",b->{
            DeviceList.Entry en=entry(slot);
            if(en!=null && en.header()) page=devices.fold(en.group)/perPage;
        }).setEnabledIf(btn->entry(slot)!=null && entry(slot).header());
    }
    private void drawIcon(GuiContext ctx,int slot) {
        DeviceList.Entry en=entry(slot);
        if(en==null) return;
        int x=en.nested()?27:19;
        ItemDrawable icon=icons.get(en.group.meta);
        if(icon==null) center("?",x,8,16,MUTED);
        else icon.draw(ctx,x,4,16,16);
    }
    private void drawRow(int slot,boolean over) {
        DeviceList.Entry en=entry(slot);
        if(en==null) return;
        DeviceList.Group g=en.group;
        int total=g.ids.size();
        int n=en.header()?g.selected(selected):0;
        boolean on=en.header()?n==total:selected.get(en.id);
        boolean some=en.header() && n>0 && !on;
        int bg=on?ACTIVE:en.header()?RAISED:CARD;
        rect(0,0,left,24,over?HOVER:bg);
        int accent=g.kind==Row.CABLE?GOLD:g.kind==Row.ME?LILAC:g.kind==Row.SINGLE?BLUE:MINT;
        int offset=en.nested()?8:0;
        if(en.nested()) {
            rect(4,0,1,24,FRAME);
            rect(4,12,5,1,FRAME);
        }
        if(on || some || en.header()) rect(0,0,2,24,on||some?MINT:accent);
        check(offset+5,7,on,some);
        rect(offset+17,2,20,20,WELL);
        int x=offset+41;
        if(en.header()) {
            text(fit(types.get(g.meta),left-x-28),x,3,TEXT);
            text("已选 "+n+" / "+total+(session.cables()?" 根":" 台"),x,14,accent);
            return;
        }
        Row r=rows.get(en.id);
        String state=r.kind==Row.CHEST?(r.meta==0?"空":"盘"):r.kind==Row.ME?"ME":r.get(POWER)==1?"开":"关";
        int color=r.kind==Row.ME?LILAC:r.get(POWER)==1?MINT:SOFT;
        if(session.data()) {
            state=r.mode.isEmpty()?""+Integer.bitCount(r.mask):r.mode;
            color=r.mode.isEmpty()?MINT:GOLD;
        }
        if (session.cables()) {
            state=r.cableState();
            color=state.equals("已接")?MINT:state.equals("线缆")?SOFT:GOLD;
        }
        text(fit(names.get(en.id),left-x-28),x,3,TEXT);
        rect(left-23,3,19,11,WELL);
        center(state,left-23,4,19,color);
        String pos="X "+r.x+"   Y "+r.y+"   Z "+r.z;
        if(width(pos)>left-x-4) pos="X"+r.x+" Y"+r.y+" Z"+r.z;
        if(width(pos)>left-x-4) pos=r.coords();
        float scale=Math.min(1f,(left-x-4f)/Math.max(1,width(pos)));
        GuiDraw.drawText(pos,x,14,scale,on?0xffabe8dc:SOFT,false);
    }
    private String deviceTip(int slot) {
        DeviceList.Entry en=entry(slot);
        if(en==null) return "";
        if(session.chests()) return types.get(en.group.meta)+(en.header()?"\n点击整组选取，右键仅选此组":
            "\nME 箱子  "+rows.get(en.id).coords()+"\n左键勾选，右键仅选此箱");
        if(en.header()) return types.get(en.group.meta)+"  GT "+en.group.meta+
            "\n点击整组选取或取消，右键仅选此组";
        Row r=rows.get(en.id);
        if(session.data()) {
            StringBuilder slots=new StringBuilder();
            for(int i=0;i<r.max;i++) if((r.mask&(1<<i))!=0) slots.append(" ").append(i+1);
            return "#"+(en.id+1)+" "+names.get(en.id)+"  "+r.coords()+"\n闪存 "+Integer.bitCount(r.mask)+" 枚，空槽 "
                +(r.max-Integer.bitCount(r.occupied))+" / "+r.max+(r.mode.isEmpty()?"":"  忙碌")
                +"\n闪存槽位"+(r.mask==0?" 无":slots)+"\n右键单选后可取样";
        }
        if (session.cables()) {
            String tip=names.get(en.id)+"   "+r.coords()+"\n已有连接 "+Row.directions(r.connected)
                +"\n能源仓待接 "+Row.directions(Math.max(0,r.get(ENERGY)))+"   已接 "+Row.directions(r.energyFaces&r.connected)
                +"\n朝向不符 "+Row.directions(r.wrong)+"   受阻 "+Row.directions(r.blocked);
            if (r.meta>=0 && r.meta<GregTechAPI.METATILEENTITIES.length &&
                    GregTechAPI.METATILEENTITIES[r.meta] instanceof MTECable) {
                MTECable c=(MTECable)GregTechAPI.METATILEENTITIES[r.meta];
                tip+="\n线缆额定 "+c.mVoltage+" EU/t × "+c.mAmperage+" A";
            }
            if (preview && selected.get(en.id)) {
                Option o=options.get(0);
                tip+="\n计划 "+o.name+" "+Row.directions(r.faces(o,draft[o.ordinal()],selected));
            }
            return tip;
        }
        return "#"+(en.id+1)+" "+names.get(en.id)+"  GT "+r.meta+"\n"+KINDS[r.kind]+"   "+r.coords()+
            (r.get(MODE)>=0?"\n工作模式 "+r.mode:"")+(r.max>1?"\n最大并行 "+r.max:"")+
            "\n左键勾选，右键仅选本机";
    }
    private void pick(int slot,int b) {
        DeviceList.Entry en=entry(slot);
        if(en==null) return;
        if(b==1) selected.clear();
        if(en.header()) en.group.toggle(selected);
        else selected.flip(en.id);
        reset();
    }
    private void drawOption(int slot,boolean over) {
        Option o=option(slot);
        if(o==null) return;
        int v=draft[o.ordinal()];
        boolean changed=v>=0;
        String value=changed?o.format(v):current(o);
        String count="×"+count(o,v);
        int ink=changed?GOLD:value.equals("开")?MINT:value.equals("混合")?BLUE:SOFT;
        rect(0,0,right,17,over?HOVER:changed?0xff413527:CARD);
        if(changed) rect(0,0,2,17,GOLD);
        text(o.name,6,4,changed?GOLD:TEXT);
        int end=right-width(count)-12;
        right(count,right-5,4,MUTED);
        String label=changed?"> "+value:value;
        int avail=end-10-width(o.name);
        if (o.number() && width(label)>avail) {
            float scale=(float)avail/width(label);
            GuiDraw.drawText(label,end-avail,5,scale,ink,false);
        } else right(fit(label,avail),end,4,ink);
    }
    private void sample() {
        int id=selected.nextSetBit(0);
        if (source>=0) source=-1;
        else if(session.data()) {
            if(selected.cardinality()!=1 || rows.get(id).mask==0) { hint="请单选一个有闪存的数据仓"; return; }
            source=id;
        }
        else if (selected.cardinality()==1 && (rows.get(id).get(FILTER)>0 || rows.get(id).get(CIRCUIT)>0)) source=id;
        else { hint="请单选可供取样的 ME 输入设备"; return; }
        filter();
    }
    private int count(Option o,int value) {
        int n=0;
        Row src=source<0?null:rows.get(source);
        for(int i=selected.nextSetBit(0);i>=0;i=selected.nextSetBit(i+1)) {
            Row r=rows.get(i);
            if(o.cable()) { n+=Integer.bitCount(r.faces(o,value,selected)); continue; }
            if (value>=0 ? r.can(o,value,src) : (o.template()?r.can(o,0,src):r.get(o)>=0)) n++;
        }
        return n;
    }
    private String current(Option o) {
        String state=null;
        for(int i=selected.nextSetBit(0);i>=0;i=selected.nextSetBit(i+1)) {
            Row r=rows.get(i);
            if (r.get(o)<0) continue;
            String v=r.current(o);
            if (state!=null && !state.equals(v)) return "混合";
            state=v;
        }
        return state==null?"":state;
    }
    private String settingTip(int slot) {
        Option o=option(slot);
        if (o==null) return "";
        int v=draft[o.ordinal()];
        if(o.cable()) return o.help+"\n匹配 "+count(o,v)+" 处，左键选择，右键取消"
            +(o==OPEN||o==CLOSE?"\n依次切换可用方向":"");
        return o.help+"\n当前 "+current(o)+"   计划 "+o.format(v)+"\n适用 "+count(o,v)+" / "+selected.cardinality()
            +(o.number()?"\n填入设定值后点击本项":o==CELL?"":"\n左键切换，右键恢复保持");
    }
    private void edit(int slot,int b) {
        Option o=option(slot);
        if (o==null || o==CELL) return;
        if (preview) { hint="预览中，可点重置重新设置"; return; }
        int v=draft[o.ordinal()];
        if (b==1) v=-1;
        else if (o.number()) {
            try { v=Integer.parseInt(number.getText().trim()); }
            catch (NumberFormatException e) { hint="请先在设定值中输入整数"; return; }
            if (v<0 || count(o,v)==0) { hint="数值超出设备范围"; return; }
        } else {
            do { if (++v>=o.choices.length) {v=-1;break;} } while(count(o,v)==0);
        }
        if (o.cable()) Arrays.fill(draft,-1);
        draft[o.ordinal()]=v;
        if (v>=0 && (o==FILTER || o==AUTO)) draft[(o==AUTO?FILTER:AUTO).ordinal()]=-1;
        hint=v<0?"":o.help;
    }
    private void cellType(int key) {
        if(types.containsKey(key)) return;
        ItemStack item=key==0?appeng.api.AEApi.instance().definitions().blocks().chest().maybeStack(1).orNull()
            :new ItemStack(net.minecraft.item.Item.func_150899_d(key>>>16),1,key&65535);
        String title=key==0?"ME 箱子 · 空槽":item.func_82833_r().replaceAll("§.","");
        types.put(key,title);
        if(item!=null) icons.put(key,new ItemDrawable(item));
    }

    private int stockIndex(int slot) {
        if(session.busy || !session.chests() || selected.isEmpty()) return -1;
        int i=preview?(slot==0?cell:-1):settingsPage*perSettings+slot;
        return i<session.stock.size()?i:-1;
    }

    private void addCell(int slot) {
        ButtonWidget<?> btn=button(rx,TOP+18*slot,right,17,(x,y,bw,bh,over)->{
            int i=stockIndex(slot);
            if(i<0) return;
            CellSupply group=session.stock.get(i);
            boolean chosen=i==cell;
            rect(0,0,bw,bh,over?HOVER:chosen?ACTIVE:CARD);
            if(chosen) rect(0,0,2,bh,preview?GOLD:MINT);
            String n="×"+group.count;
            String label=types.get(group.type);
            text(fit(label,bw-width(n)-30),21,4,chosen?MINT:TEXT);
            right(n,bw-4,4,group.count<selected.cardinality()?GOLD:SOFT);
        },()->{
            int i=stockIndex(slot);
            if(i<0) return "";
            CellSupply group=session.stock.get(i);
            StringBuilder slots=new StringBuilder();
            for(int j=0;j<36;j++) if((group.slots&(1L<<j))!=0)
                slots.append(j<9?" 快捷":" 背包").append(j<9?j+1:j-8);
            return types.get(group.type)+" ×"+group.count+"\n来源"+slots+
                "\n按完整元件数据分组，旧元件和内容退回背包\n左键选择，右键取消";
        },b->{
            if(preview) return;
            cell=b==1?-1:stockIndex(slot);
            hint=cell<0?"":types.get(session.stock.get(cell).type)+" ×"+selected.cardinality();
        });
        btn.overlay((ctx,a,b,d,e,t)->{
            int i=stockIndex(slot);
            if(i>=0) icons.get(session.stock.get(i).type).draw(ctx,3,1,15,15);
        });
        btn.onMouseScrolled((dir,amount)->turn(true,dir.isUp()?-1:1))
            .setEnabledIf(b->stockIndex(slot)>=0);
    }

    private void submitCells() {
        if(cell<0 || selected.isEmpty()) { hint="先选箱子，再选背包元件";return; }
        if(session.stock.get(cell).count<selected.cardinality()) { hint="元件不足，请减少选择或补货后刷新";return; }
        if(!preview) {
            preview=true;
            settingsPage=0;
            hint="请核对箱子和新元件，内容留在旧元件内";
            return;
        }
        Request req=new Request(session.revision,-1,selected);
        req.page=Row.CHEST;
        req.cell=cell;
        hint="";
        session.submit(req);
    }

    private int stickAction(int slot) {
        if(!session.data() || session.busy || preview || selected.isEmpty()) return -1;
        int i=settingsPage*perSettings+slot;
        if(i==0) return Request.TAKE;
        if(i==1) return Request.FILL;
        if(i==2 && source>=0) return Request.COPY;
        i-=source>=0?3:2;
        return i<session.stock.size()?i:-1;
    }

    private String stickLabel(int action) {
        if(action==Request.COPY) return "按模板写入空白闪存";
        if(action==Request.TAKE) return "取出全部闪存";
        if(action==Request.FILL) return "按背包顺序装入";
        if(action<0 || action>=session.stock.size()) return "";
        CellSupply group=session.stock.get(action);
        int slot=Long.numberOfTrailingZeros(group.slots);
        return (group.blank?"空白":"原盘")+(slot<9?" · 快捷 "+(slot+1):" · 背包 "+(slot-8))+" ×"+group.count;
    }

    private String stickHelp(int action) {
        if(action==Request.COPY) return "按模板槽位写入，跳过已占用的槽和超出容量的槽。每份消耗一枚空白闪存";
        if(action==Request.TAKE) return "取回所选仓里的闪存，保留数据。背包没有空格时停止";
        if(action==Request.FILL) return "移动所有背包闪存，先快捷栏再主背包，按列表顺序逐仓填满空槽";
        if(action<0 || action>=session.stock.size()) return "";
        StringBuilder slots=new StringBuilder();
        long mask=session.stock.get(action).slots;
        for(int i=0;i<36;i++) if((mask&(1L<<i))!=0)
            slots.append(i<9?" 快捷":" 背包").append(i<9?i+1:i-8);
        int output=session.stock.get(action).recipeOutput;
        return (output==0?"":"配方产物 "+types.get(output)+"\n")+"每仓放一枚到首个空槽，同数据分组\n来源"+slots;
    }

    private void addStick(int slot) {
        button(rx,TOP+18*slot,right,17,(x,y,bw,bh,over)->{
            int a=stickAction(slot);
            if(a==-1) return;
            rect(x,y,bw,bh,over?HOVER:cell==a?ACTIVE:CARD);
            if(a==cell) rect(x,y,2,bh,MINT);
            text(fit(stickLabel(a),bw-12),x+6,y+4,cell==a?MINT:a>=0?SOFT:a==Request.TAKE?GOLD:TEXT);
        },()->stickHelp(stickAction(slot)),b->{
            cell=b==1?-1:stickAction(slot);
            hint=cell==-1?"":stickLabel(cell);
        }).onMouseScrolled((dir,amount)->turn(true,dir.isUp()?-1:1)).setEnabledIf(b->stickAction(slot)!=-1);
    }

    private int stickCount() {
        int need=0;
        for(int i=selected.nextSetBit(0);i>=0;i=selected.nextSetBit(i+1)) {
            need+=rows.get(i).stickCapacity(cell,source<0?null:rows.get(source));
        }
        if(cell==Request.TAKE) return need;
        if(cell>=0) return Math.min(need,session.stock.get(cell).count);
        int supply=0;
        for(CellSupply g:session.stock) if(cell!=Request.COPY || g.blank) supply+=g.count;
        return Math.min(need,supply);
    }

    private void stickPreview() {
        center(fit(stickLabel(cell),right-6),rx,TOP+10,right,MINT);
        center("已选 "+selected.cardinality()+" 仓",rx,TOP+29,right,SOFT);
        center((cell==Request.TAKE?"最多取回 ":cell==Request.COPY?"最多用空白闪存 ":"最多装入 ")+stickCount()+" 枚",rx,TOP+47,right,TEXT);
        center(cell==Request.COPY?"模板 #"+(source+1)+" · 保持原槽位":cell==Request.TAKE?"背包满时停止":cell==Request.FILL?"逐仓填满空槽":"每仓放入一枚",rx,TOP+69,right,GOLD);
        center(cell==Request.TAKE?"仅取闪存，保留数据":"保留已占用的槽",rx,TOP+86,right,SOFT);
        center("跳过忙碌或已变化的仓",rx,TOP+103,right,MUTED);
    }

    private void submitSticks() {
        if(cell==-1 || selected.isEmpty()) { hint="先选数据仓，再选闪存操作"; return; }
        if(!preview) {
            if(stickCount()==0) {
                hint=cell==Request.COPY?"请检查空白闪存和对应空槽":"没有可处理的闪存或槽位";
                return;
            }
            preview=true;
            settingsPage=0;
            hint="请核对操作，材料不足时只处理可用数量";
            return;
        }
        Request req=new Request(session.revision,cell==Request.COPY?source:-1,selected);
        req.page=Row.DATA;
        req.cell=cell;
        session.submit(req);
    }

    private void submit() {
        if(session.data()) { submitSticks(); return; }
        if(session.chests()) { submitCells();return; }
        if (!preview) {
            List<Option> edits=new ArrayList<>();
            for (Option o:options) if (draft[o.ordinal()]>=0) edits.add(o);
            if (edits.isEmpty()) {hint="请先选设备并修改至少一项设置";return;}
            options.clear(); options.addAll(edits); settingsPage=0; preview=true;
            hint="已选 "+selected.cardinality()+" 台，拟改 "+options.size()+" 项，请核对各页";
            if (session.cables()) hint="仅执行所选操作，检查方向后再确认";
            if (edits.contains(AUTO) || edits.contains(FILTER) || edits.contains(CIRCUIT)) hint="注意：可能清空或覆盖过滤列表或电路";
            if (edits.contains(VOID) && draft[VOID.ordinal()]>0) hint="注意：溢出产物可能被永久销毁";
            return;
        }
        Request req=new Request(session.revision,options.contains(FILTER)||options.contains(CIRCUIT)?source:-1,selected);
        req.page=session.page;
        System.arraycopy(draft,0,req.changes,0,draft.length);
        hint="";
        session.submit(req);
    }
}
