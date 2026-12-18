package net.zhaiji.shatter;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.zhaiji.shatter.client.event.ClientEventManager;
import net.zhaiji.shatter.config.ShatterClientConfig;

@Mod(value = Shatter.MOD_ID, dist = Dist.CLIENT)
public class ShatterClient {
    public ShatterClient(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, ShatterClientConfig.SPEC);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ClientEventManager.init(modEventBus, NeoForge.EVENT_BUS);
    }
}
