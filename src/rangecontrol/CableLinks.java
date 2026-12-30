package rangecontrol;

import java.util.Arrays;
import java.util.Map;
import gregtech.GTMod;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.*;
import gregtech.api.metatileentity.implementations.*;
import tectech.thing.metaTileEntity.hatch.MTEHatchDynamoMulti;
import tectech.thing.metaTileEntity.hatch.MTEHatchEnergyMulti;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import static rangecontrol.Option.*;

/** Server-only snapshot. The client selects an action, never supplies coordinates or face masks. */
final class CableLinks {
    private final Target target;
    private final MTECable cable;
    private final CommonBaseMetaTileEntity[] ends=new CommonBaseMetaTileEntity[6];
    private final IMetaTileEntity[] machines=new IMetaTileEntity[6];
    private final ForgeDirection[] facing=new ForgeDirection[6];

    CableLinks(Target t,EntityPlayer player,Box box) {
        target=t;
        cable=(MTECable)t.machine;
        t.row.peers=new int[6];
        Arrays.fill(t.row.peers,-1);
        for(ForgeDirection d:ForgeDirection.VALID_DIRECTIONS) inspect(t.row,d,player,box);
    }

    // Join an unordered pair once. Directional edits may start at either endpoint.
    void indexPeers(Map<CommonBaseMetaTileEntity,Integer> ids,int self) {
        Row r=target.row;
        for(int i=0;i<6;i++) if(machines[i] instanceof MTECable) {
            Integer id=ids.get(ends[i]);
            if(id==null) {
                for(Option o:new Option[]{OPEN,CLOSE,JOIN}) remove(r,o,1<<i);
            } else {
                r.peers[i]=id;
                if(id<self && !((MTECable)machines[i]).isConnectedAtSide(ForgeDirection.getOrientation(i).getOpposite()))
                    remove(r,JOIN,1<<i);
            }
        }
    }
    private static void remove(Row r,Option o,int bit) {
        if(r.get(o)<0) return;
        int mask=r.get(o)&~bit;
        r.put(o,mask==0?-1:mask);
    }

    private static boolean onlyCable(World w,CommonBaseMetaTileEntity hatch,ForgeDirection expected) {
        for(ForgeDirection d:ForgeDirection.VALID_DIRECTIONS) {
            if(d==expected) continue;
            int x=hatch.field_145851_c+d.offsetX,z=hatch.field_145849_e+d.offsetZ;
            if(!w.func_72863_F().func_73149_a(x>>4,z>>4)) return false;
            TileEntity te=w.func_147438_o(x,hatch.field_145848_d+d.offsetY,z);
            if(te instanceof BaseMetaPipeEntity && ((BaseMetaPipeEntity)te).getMetaTileEntity() instanceof MTECable)
                return false;
        }
        return true;
    }

    private void inspect(Row r,ForgeDirection d,EntityPlayer player,Box box) {
        int i=d.ordinal(),bit=d.flag;
        boolean linked=cable.isConnectedAtSide(d);
        if(linked) r.connected|=bit;
        World w=player.field_70170_p;
        int x=target.row.x+d.offsetX,y=target.row.y+d.offsetY,z=target.row.z+d.offsetZ;
        if(y<0 || y>=256 || !w.func_72863_F().func_73149_a(x>>4,z>>4)
                || !Target.accessible(player,target.tile,i)) return;
        ForgeDirection back=d.getOpposite();
        TileEntity te=w.func_147438_o(x,y,z);
        boolean manual=cable.getGT6StyleConnection();
        boolean add=manual && !GTMod.proxy.costlyCableConnection;
        boolean send=cable.letsOut(target.tile.getCoverAtSide(d));
        boolean receive=cable.letsIn(target.tile.getCoverAtSide(d));
        if(te==null && w.func_147437_c(x,y,z)) {
            if(linked && manual) r.offer(CLOSE,bit);
            if(!linked && add && (send||receive)) r.offer(OPEN,bit);
            return;
        }
        if(!(te instanceof CommonBaseMetaTileEntity)) return;
        CommonBaseMetaTileEntity end=(CommonBaseMetaTileEntity)te;
        if(!Target.accessible(player,end,back.ordinal())) return;
        IMetaTileEntity m=end.getMetaTileEntity();
        Option type;
        if(m instanceof MTEHatch && ((MTEHatch)m).getConnectionType()!=MTEHatch.ConnectionType.CABLE) return;
        if(m instanceof MTEHatchEnergy || m instanceof MTEHatchEnergyMulti) type=ENERGY;
        else if(m instanceof MTEHatchDynamo || m instanceof MTEHatchDynamoMulti) type=DYNAMO;
        else if(m instanceof MTEBasicMachine) type=CONSUMER;
        else if(m instanceof MTECable) type=JOIN;
        else return;
        ends[i]=end;
        machines[i]=m;
        facing[i]=end.getFrontFacing();
        if(type==ENERGY) r.energyFaces|=bit;
        if(linked && manual) {
            r.offer(CLOSE,bit);
            if(type==ENERGY) r.offer(UNPLUG,bit);
        }
        byte a=target.tile.getColorization(),b=end.getColorization();
        boolean colors=a<0 || b<0 || a==b;
        if(type==ENERGY && end.getFrontFacing()!=back) {
            r.wrong|=bit;
            // Rotation is a separate, explicit action. Never turn a hatch outside the box.
            if(!linked && add && colors && send && box.contains(x,y,z) && end.isValidFacing(back)
                    && ((MTEHatch)m).isEnetInput() && end.getCoverAtSide(back).letsEnergyIn()
                    && onlyCable(w,end,back)) r.offer(ALIGN,bit);
            return;
        }
        boolean ok;
        if(type==JOIN) {
            MTECable peer=(MTECable)m;
            ok=(cable.getClass().isInstance(peer)||peer.getClass().isInstance(cable))
                && (send && peer.letsIn(end.getCoverAtSide(back)) ||
                    receive && peer.letsOut(end.getCoverAtSide(back)));
        } else if(type==DYNAMO) ok=receive && end.outputsEnergyTo(back,false);
        else ok=send && end.inputEnergyFrom(back,false);
        if(!colors || !ok || (!linked && !add)) { r.blocked|=bit; return; }
        if(!linked) {
            r.offer(type,bit);
            r.offer(OPEN,bit);
        }
    }

    int apply(Request req,EntityPlayer player,Box box) {
        Option action=req.cableAction();
        int bits=target.row.faces(action,req.changes[action.ordinal()],req.selected);
        int changed=0;
        for(ForgeDirection d:ForgeDirection.VALID_DIRECTIONS) {
            if((bits & d.flag)==0) continue;
            int i=d.ordinal();
            CommonBaseMetaTileEntity end=ends[i];
            IMetaTileEntity machine=machines[i];
            ForgeDirection before=facing[i];
            // A removed neighbour may now be an allowed open-air endpoint. It was not previewed.
            ends[i]=null;
            machines[i]=null;
            facing[i]=null;
            Row now=new Row();
            inspect(now,d,player,box);
            if(now.get(action)<0 || end!=ends[i] || machine!=machines[i] || before!=facing[i]) continue;
            boolean turn=action==ALIGN;
            boolean done=false;
            try {
                if(turn) {
                    end.setFrontFacing(d.getOpposite());
                    if(!end.inputEnergyFrom(d.getOpposite(),false)) continue;
                }
                if(action==CLOSE || action==UNPLUG) {
                    cable.disconnect(d);
                    done=!cable.isConnectedAtSide(d);
                } else done=cable.connect(d)>0 && cable.isConnectedAtSide(d);
                if(done) {
                    changed++;
                    notifyChange(target.tile);
                    if(turn || machine instanceof MTECable) notifyChange(end);
                }
            } finally {
                if(turn && !done) end.setFrontFacing(before);
            }
        }
        return changed;
    }

    private static void notifyChange(CommonBaseMetaTileEntity tile) {
        tile.func_70296_d();
        tile.issueClientUpdate();
        tile.issueBlockUpdate();
    }
}
