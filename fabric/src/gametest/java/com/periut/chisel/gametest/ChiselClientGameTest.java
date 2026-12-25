package com.periut.chisel.gametest;

import com.periut.chisel.Chisel;
import com.periut.chisel.block.ChiselGroupLookup;
import com.periut.chisel.item.ChiselItem;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;

/** Screenshots connected textures and the chisel screen. Look at them; nothing is compared. */
public class ChiselClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode creative @a");
            world.getServer().runCommand("time set noon");
            context.waitTicks(60);
            world.getServer().runCommand("execute at @p run tp @p ~ ~ ~ 0 0");
            String[] wall = {"bubble/glass", "chrono/glass", "array/blue_concrete", "braid/coal_block", "cut/andesite"};
            for (int i = 0; i < wall.length; i++) {
                int x = 8 - i * 4;
                world.getServer().runCommand("execute at @p run fill ~" + (x - 2) + " ~ ~9 ~" + x + " ~2 ~9 chisel:" + wall[i]);
            }
            context.waitTicks(60);
            context.takeScreenshot("connected_textures");

            open(context, world, Items.STONE);
            context.takeScreenshot("chisel_screen");

            context.runOnClient(client -> client.player.closeContainer());
            context.waitTicks(10);
            List<Item> many = BuiltInRegistries.ITEM.stream().skip(1).limit(70).toList();
            many.forEach(item -> ChiselGroupLookup.addItemToGroup("paging_test", BuiltInRegistries.ITEM.getKey(item)));
            ChiselGroupLookup.addItemToGroup("paging_test", BuiltInRegistries.ITEM.getKey(Items.SPONGE));
            open(context, world, Items.SPONGE);
            context.takeScreenshot("chisel_screen_paged");
        }
    }

    private static void open(ClientGameTestContext context, TestSingleplayerContext world, Item input) {
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().get(0);
            ItemStack chisel = new ItemStack(Chisel.chiselSupplier.get());
            chisel.set(DataComponents.BUNDLE_CONTENTS,
                    new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(new ItemStack(input, 12)))));
            player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
            player.inventoryMenu.broadcastChanges();
        });
        context.waitTicks(10);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().get(0);
            player.openMenu((ChiselItem) Chisel.chiselSupplier.get());
        });
        context.waitTicks(20);
    }
}
