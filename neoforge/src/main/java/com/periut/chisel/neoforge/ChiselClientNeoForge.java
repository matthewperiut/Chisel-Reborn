package com.periut.chisel.neoforge;

import com.periut.chisel.Chisel;
import com.periut.chisel.gui.ChiselScreen;
import com.periut.chisel.gui.ChiselScreenHandler;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = Chisel.MOD_ID, dist = Dist.CLIENT)
public class ChiselClientNeoForge {
    public ChiselClientNeoForge(IEventBus modEventBus) {
        modEventBus.addListener(RegisterEvent.class, event -> event.register(ClientRegistries.MENU_SCREEN,
                Identifier.fromNamespaceAndPath(Chisel.MOD_ID, "chisel_screen_handler"),
                () -> (MenuScreens.ScreenConstructor<ChiselScreenHandler, ChiselScreen>) ChiselScreen::new));
    }
}
