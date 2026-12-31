package rangecontrol;

import java.util.*;

public final class GroupingTest {
    private static Row row(int kind,int meta,int y,int x,int z) {
        Row r=new Row();
        r.kind=kind; r.meta=meta;
        r.x=x; r.y=y; r.z=z;
        return r;
    }
    private static void check(boolean test,String reason) {
        if (!test) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        DeviceList list=new DeviceList();
        List<Row> rows=Arrays.asList(
            row(Row.ME,5,70,0,0), row(Row.MULTI,12,71,1,0), row(Row.SINGLE,1,6,0,0),
            row(Row.MULTI,2,64,20,0), row(Row.MULTI,12,70,9,1),
            row(Row.MULTI,12,70,9,-1), row(Row.MULTI,12,70,-9,3));
        rows.get(1).name="custom"; rows.get(2).name="custom";
        list.filter(rows,i->true);
        check(list.groups.size()==4 && list.entries.size()==8,"group by GT metadata");
        DeviceList.Group first=list.groups.get(0);
        check(first.ids.equals(Arrays.asList(6,5,4,1)),"count order, then Y/X/Z");
        check(list.entries.get(0).header() && list.entries.get(1).nested(),"nested display");
        check(list.entries.get(5).id==3 && list.entries.get(6).id==2 && list.entries.get(7).id==0,"categories");
        BitSet selected=new BitSet();
        selected.set(0); selected.set(4);
        check(first.selected(selected)==1,"partial");
        first.toggle(selected);
        check(selected.cardinality()==5 && selected.get(0) && selected.get(6),"complete group");
        check(list.fold(first)==0 && list.entries.size()==4 && first.selected(selected)==4,"collapse");
        check(list.entries.get(1).id==3,"next group");
        list.fold(first);
        check(list.entries.get(4).id==1,"stable after expand");
        first.toggle(selected);
        check(selected.cardinality()==1 && selected.get(0),"clear only this type");
        list.filter(rows,i->i==1 || i==4);
        selected.clear();
        list.groups.get(0).toggle(selected);
        check(selected.equals(list.matches) && selected.cardinality()==2,"filtered group");
        list.filter(rows,i->false);
        check(list.groups.isEmpty() && list.entries.isEmpty() && list.matches.isEmpty(),"empty");
        rows=new ArrayList<>();
        for(int i=0;i<Request.LIMIT;i++) rows.add(row(Row.MULTI,i%2,80,-i,0));
        list.filter(rows,i->i!=13);
        selected.clear();
        list.groups.get(1).toggle(selected);
        check(selected.cardinality()==255 && selected.get(511) && !selected.get(13),"multi-page group, exclude template");
        Request req=new Request(23,13,selected);
        req.changes[Option.POWER.ordinal()]=0;
        check(req.valid(23,rows.size()),"unchanged server indices");
        Row cable=row(Row.CABLE,3,0,0,0);
        cable.peers=new int[]{-1,-1,-1,-1,-1,3};
        cable.offer(Option.OPEN,16);
        cable.offer(Option.OPEN,32);
        selected.clear(); selected.set(1);
        check(cable.faces(Option.OPEN,-1,selected)==16,"hidden unselected peer");
        selected.set(3);
        check(cable.faces(Option.OPEN,5,selected)==32,"one selected direction");
        Request links=new Request(5,-1,selected);
        links.changes[Option.OPEN.ordinal()]=5;
        check(!links.valid(5,4),"wrong page");
        links.page=Row.CABLE;
        check(links.valid(5,4),"single link action");
        links.changes[Option.CLOSE.ordinal()]=4;
        check(!links.valid(5,4),"conflicting directions");
        links.changes[Option.CLOSE.ordinal()]=-1;
        links.changes[Option.OPEN.ordinal()]=6;
        check(!links.valid(5,4),"unknown direction");
        Request exchange=new Request(5,-1,selected);
        exchange.page=Row.CHEST;
        check(!exchange.valid(5,4),"no cell");
        exchange.cell=0;
        check(exchange.valid(5,4),"valid swap");
        exchange.changes[Option.POWER.ordinal()]=1;
        check(!exchange.valid(5,4),"reject mixed job");
        exchange.changes[Option.POWER.ordinal()]=-1;
        exchange.page=0;
        check(!exchange.valid(5,4),"reject cell on machine tab");
        Row template=row(Row.DATA,145,0,0,0), hatch=row(Row.DATA,145,1,0,0);
        template.mask=(1<<15)|5;
        hatch.max=4;
        hatch.occupied=hatch.mask=1;
        check(hatch.stickCapacity(Request.COPY,template)==1,"copy only free in-range slots");
        check(hatch.stickCapacity(Request.FILL,null)==3 && hatch.stickCapacity(Request.TAKE,null)==1,"fill and take");
        hatch.mode="忙";
        check(hatch.stickCapacity(Request.COPY,template)==0,"busy");
        Request copy=new Request(5,2,selected);
        copy.page=Row.DATA;
        copy.cell=Request.COPY;
        check(copy.valid(5,4),"copy from unselected template");
        copy.cell=Request.TAKE;
        check(!copy.valid(5,4),"template forbidden on take");
        copy.cell=-5;
        check(!copy.valid(5,4),"unknown action");
        System.out.println("GroupingTest OK");
    }
}
