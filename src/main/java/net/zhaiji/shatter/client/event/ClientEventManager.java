package net.zhaiji.shatter.client.event;

import net.neoforged.bus.api.IEventBus;

public class ClientEventManager {
    public static void init(IEventBus modBus, IEventBus gameBus) {
        modBusListener(modBus);
        gameBusListener(gameBus);
    }

    public static void modBusListener(IEventBus modBus) {
        modBus.addListener(ClientEventHandler::handlerModConfigEvent$Loading);
        modBus.addListener(ClientEventHandler::handlerModConfigEvent$Reloading);
        modBus.addListener(ClientEventHandler::handlerRegisterKeyMappingsEvent);
    }

    public static void gameBusListener(IEventBus gameBus) {
        gameBus.addListener(ClientEventHandler::handlerClientTickEvent$Post);
        gameBus.addListener(ClientEventHandler::handlerInputEvent$Key);
        gameBus.addListener(ClientEventHandler::handlerInputEvent$MouseButton$Pre);
        gameBus.addListener(ClientEventHandler::handlerScreenEvent$Opening);
        gameBus.addListener(ClientEventHandler::handlerScreenEvent$Init$Post);
    }
}
