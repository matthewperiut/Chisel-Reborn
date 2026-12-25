package com.periut.chisel.gametest;

import com.periut.chisel.Chisel;
import com.periut.chisel.block.ChiselGroupLookup;
import com.periut.chisel.gui.ChiselScreenHandler;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;

/** Drives the chisel menu the way a client does and checks no block is lost or duplicated. */
public class ChiselGameTest {
    // Menu slot numbers: 0 input, 1-60 variants, 61-87 inventory, 88-96 hotbar.
    private static final int HOTBAR = 88;

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        player.getInventory().setSelectedSlot(4);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Chisel.chiselSupplier.get()));
        return player;
    }

    private static ChiselScreenHandler open(ServerPlayer player) {
        return new ChiselScreenHandler(1, player.getInventory());
    }

    private static void click(ChiselScreenHandler menu, ServerPlayer player, int slot, int button, ContainerInput input) {
        menu.clicked(slot, button, input, player);
    }

    private static int stored(ServerPlayer player) {
        BundleContents contents = player.getMainHandItem().get(DataComponents.BUNDLE_CONTENTS);
        return contents == null ? 0 : contents.itemCopyStream().mapToInt(ItemStack::getCount).sum();
    }

    /** Blocks the player owns: inventory, cursor and chisel input. Variant previews are not owned. */
    private static int owned(ChiselScreenHandler menu, ServerPlayer player) {
        int total = menu.getSlot(0).getItem().getCount() + menu.getCarried().getCount();
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (!(stack.getItem() instanceof com.periut.chisel.item.ChiselItem)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static ChiselScreenHandler withStone(ServerPlayer player, int count) {
        ChiselScreenHandler menu = open(player);
        menu.setCarried(new ItemStack(Items.STONE, count));
        click(menu, player, 0, 0, ContainerInput.PICKUP);
        check(menu.getSlot(0).getItem().getCount() == count, "input not filled");
        check(stored(player) == count, "input not saved to the chisel immediately");
        check(menu.getSlot(1).getItem().getCount() == count, "variants not shown");
        return menu;
    }

    @GameTest
    public void takeConvertsBlocks(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = withStone(player, 32);
        click(menu, player, 2, 1, ContainerInput.PICKUP); // right click: half
        check(menu.getCarried().getCount() == 16 && stored(player) == 16, "right click must take half and keep half");
        check(owned(menu, player) == 32, "right click lost blocks");
        click(menu, player, 2, 0, ContainerInput.PICKUP); // left click: the rest onto the cursor
        check(menu.getCarried().getCount() == 32 && stored(player) == 0, "left click must take the rest");
        check(menu.getSlot(2).getItem().isEmpty(), "variants must clear once the input is empty");
        helper.succeed();
    }

    @GameTest
    public void shiftClickAddsAndTakes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = withStone(player, 1);
        player.getInventory().setItem(0, new ItemStack(Items.STONE, 5));
        click(menu, player, HOTBAR, 0, ContainerInput.QUICK_MOVE);
        check(stored(player) == 6 && menu.getSlot(2).getItem().getCount() == 6, "shift click must update variants");
        click(menu, player, 2, 0, ContainerInput.QUICK_MOVE);
        check(stored(player) == 0 && owned(menu, player) == 6, "shift click take lost or made blocks");
        helper.succeed();
    }

    @GameTest
    public void otherTakes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = withStone(player, 20);
        click(menu, player, 3, 0, ContainerInput.THROW);
        check(stored(player) == 19, "drop one");
        click(menu, player, 3, 2, ContainerInput.SWAP);
        check(player.getInventory().getItem(2).getCount() == 19 && stored(player) == 0, "number key take");
        helper.succeed();
    }

    @GameTest
    public void doubleClickSkipsPreviews(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = withStone(player, 10);
        menu.setCarried(new ItemStack(menu.getSlot(2).getItem().getItem(), 1));
        click(menu, player, HOTBAR + 8, 0, ContainerInput.PICKUP_ALL);
        check(menu.getCarried().getCount() == 1, "double click collected a preview for free");
        check(stored(player) == 10, "double click changed the input");
        helper.succeed();
    }

    @GameTest
    public void chiselCannotBeMoved(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        ChiselScreenHandler menu = withStone(player, 8);
        ItemStack chisel = player.getMainHandItem();
        click(menu, player, 70, 4, ContainerInput.SWAP); // number key over an empty inventory slot
        click(menu, player, HOTBAR + 4, 0, ContainerInput.PICKUP);
        click(menu, player, HOTBAR + 4, 0, ContainerInput.QUICK_MOVE);
        click(menu, player, HOTBAR + 4, 0, ContainerInput.THROW);
        click(menu, player, 70, 40, ContainerInput.SWAP); // unrelated offhand swap still allowed
        check(player.getMainHandItem() == chisel && menu.stillValid(player), "chisel left the hand");
        menu.removed(player);
        check(player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "closing overwrote the first hotbar slot");
        check(stored(player) == 8, "contents not kept");
        helper.succeed();
    }

    @GameTest
    public void menuInvalidOnceChiselLeaves(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = withStone(player, 8);
        ItemStack chisel = player.getMainHandItem();
        player.getInventory().setItem(4, new ItemStack(Items.DIAMOND_SWORD));
        player.getInventory().setItem(20, chisel);
        check(!menu.stillValid(player), "menu must close");
        menu.removed(player);
        check(player.getMainHandItem().is(Items.DIAMOND_SWORD) && player.getMainHandItem().get(DataComponents.BUNDLE_CONTENTS) == null,
                "closing wrote onto the wrong item");
        check(player.getInventory().getItem(20) == chisel && chisel.get(DataComponents.BUNDLE_CONTENTS) != null, "chisel lost its blocks");
        helper.succeed();
    }

    @GameTest
    public void oversizedStacksAreReturned(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = open(player);
        // Stack size mods can put more than 99 on the cursor.
        menu.setCarried(new ItemStack(Items.STONE, 200));
        click(menu, player, 0, 0, ContainerInput.PICKUP);
        check(menu.getSlot(0).getItem().getCount() <= 99, "input not capped");
        check(owned(menu, player) == 200, "blocks above the cap were destroyed: " + owned(menu, player));
        check(stored(player) == menu.getSlot(0).getItem().getCount(), "saved count differs");
        menu.removed(player);
        check(owned(menu, player) == 200, "closing destroyed blocks");
        helper.succeed();
    }

    @GameTest
    public void pagesShowEveryVariant(GameTestHelper helper) {
        for (int i = 0; i < 70; i++) {
            ChiselGroupLookup.addItemToGroup("chisel_test", BuiltInRegistries.ITEM.getKey(
                    BuiltInRegistries.ITEM.byId(i + 1)));
        }
        ServerPlayer player = player(helper);
        ChiselScreenHandler menu = open(player);
        menu.getSlot(0).set(new ItemStack(BuiltInRegistries.ITEM.byId(70), 1));
        click(menu, player, -999, 0, ContainerInput.QUICK_CRAFT);
        if (menu.pageCount() > 1) {
            var first = menu.getSlot(1).getItem().getItem();
            check(menu.clickMenuButton(player, 1) && menu.page() == 1, "next page");
            check(!menu.getSlot(1).getItem().is(first), "page did not change");
        }
        helper.succeed();
    }

    @GameTest
    public void lookalikeNamesAreNotOneGroup(GameTestHelper helper) {
        check(ChiselGroupLookup.sameGroup(Items.STONE, Items.STONE_BRICKS), "stone family");
        check(!ChiselGroupLookup.sameGroup(Items.STONE, Items.REDSTONE_ORE), "stone must not become redstone ore");
        check(!ChiselGroupLookup.sameGroup(Items.STONE, BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("glowstone"))),
                "stone must not become glowstone");
        helper.succeed();
    }

    @GameTest
    public void dataLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (String name : new String[] {"braid/mangrove_planks", "vertical/bamboo_planks", "array/glowstone"}) {
            var recipe = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("chisel", "stonecutting/" + name));
            check(server.getRecipeManager().byKey(recipe).isPresent(), "missing stonecutter recipe " + name);
        }
        check(ChiselGroupLookup.sameGroup(Items.CHERRY_PLANKS,
                BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("chisel", "braid/cherry_planks"))), "cherry set");
        helper.succeed();
    }

    @GameTest
    public void lootConditionsApply(GameTestHelper helper) {
        ItemStack silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        check(drops(helper, "array/glowstone", new ItemStack(Items.DIAMOND_PICKAXE)).stream()
                .allMatch(stack -> stack.is(Items.GLOWSTONE_DUST)), "glowstone without silk touch drops dust");
        check(drops(helper, "array/glowstone", silk).stream().anyMatch(stack -> !stack.is(Items.GLOWSTONE_DUST)), "silk touch glowstone");
        check(drops(helper, "bubble/glass", ItemStack.EMPTY).isEmpty(), "glass needs silk touch");
        check(drops(helper, "bubble/glass", silk).size() == 1, "silk touch glass");
        helper.succeed();
    }

    private static List<ItemStack> drops(GameTestHelper helper, String name, ItemStack tool) {
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("chisel", name));
        return Block.getDrops(block.defaultBlockState(), helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null, null, tool);
    }
}
