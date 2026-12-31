package rangecontrol;

import java.io.File;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.server.MinecraftServer;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Test-only entry point. Only run in the disposable namespace made by run.sh. */
@Mod(modid="rclab", version="test", name="Range Lab")
public class Runner {
    private boolean done;

    @Mod.EventHandler
    public void init(FMLServerStartedEvent event) {
        if (Boolean.getBoolean("rc.disposableLab") && new File("test.trigger").isFile()) {
            // Keep the fixture loaded on an empty dedicated server.
            ForgeChunkManager.setForcedChunkLoadingCallback(this,(tickets,world)->{});
            ForgeChunkManager.Ticket ticket=ForgeChunkManager.requestTicket(this,
                net.minecraftforge.common.DimensionManager.getWorld(0),ForgeChunkManager.Type.NORMAL);
            for(int x=-1;x<=3;x++) for(int z=-1;z<=1;z++)
                ForgeChunkManager.forceChunk(ticket,new ChunkCoordIntPair(x,z));
            FMLCommonHandler.instance().bus().register(this);
        }
    }

    @SubscribeEvent
    public void run(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        done = true;
        try {
            Integration.run();
            System.out.println("RCLAB OK");
        } catch (Throwable ex) {
            ex.printStackTrace();
            System.out.println("RCLAB FAILED");
        } finally {
            MinecraftServer.func_71276_C().func_71263_m();
        }
    }
}
