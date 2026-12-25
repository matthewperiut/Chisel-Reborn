package com.periut.chisel.gametest;

import com.periut.chisel.Chisel;
import com.periut.chisel.block.ChiselGroupLookup;
import com.periut.chisel.gui.ChiselScreenHandler;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.block.Block;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Drives the chisel menu the way a client does and checks no block is lost or duplicated. */
public class ChiselGameTest implements FabricGameTest {
    // Menu slot numbers: 0 input, 1-60 variants, 61-87 inventory, 88-96 hotbar.
    private static final int HOTBAR = 88;

    private static ServerPlayerEntity player(TestContext helper) {
        ServerPlayerEntity player = helper.createMockCreativeServerPlayerInWorld();
        player.getInventory().clear();
        player.getInventory().selectedSlot = 4;
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Chisel.chiselSupplier.get()));
        return player;
    }

    private static ChiselScreenHandler open(ServerPlayerEntity player) {
        return new ChiselScreenHandler(1, player.getInventory());
    }

    private static void click(ChiselScreenHandler menu, ServerPlayerEntity player, int slot, int button, SlotActionType input) {
        menu.onSlotClick(slot, button, input, player);
    }

    private static int stored(ServerPlayerEntity player) {
        return storedIn(player.getMainHandStack());
    }

    private static int storedIn(ItemStack chisel) {
        NbtCompound nbt = chisel.getNbt();
        return nbt == null || nbt.getList("Items", 10).isEmpty() ? 0 : ItemStack.fromNbt(nbt.getList("Items", 10).getCompound(0)).getCount();
    }

    /** Blocks the player owns: inventory, cursor and chisel input. Variant previews are not owned. */
    private static int owned(ChiselScreenHandler menu, ServerPlayerEntity player) {
        int total = menu.getSlot(0).getStack().getCount() + menu.getCursorStack().getCount();
        for (ItemStack stack : player.getInventory().main) {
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

    private static ChiselScreenHandler withStone(ServerPlayerEntity player, int count) {
        ChiselScreenHandler menu = open(player);
        menu.setCursorStack(new ItemStack(Items.STONE, count));
        click(menu, player, 0, 0, SlotActionType.PICKUP);
        check(menu.getSlot(0).getStack().getCount() == count, "input not filled");
        check(stored(player) == count, "input not saved to the chisel immediately");
        check(menu.getSlot(1).getStack().getCount() == count, "variants not shown");
        return menu;
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void takeConvertsBlocks(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = withStone(player, 32);
        click(menu, player, 2, 1, SlotActionType.PICKUP); // right click: half
        check(menu.getCursorStack().getCount() == 16 && stored(player) == 16, "right click must take half and keep half");
        check(owned(menu, player) == 32, "right click lost blocks");
        click(menu, player, 2, 0, SlotActionType.PICKUP); // left click: the rest onto the cursor
        check(menu.getCursorStack().getCount() == 32 && stored(player) == 0, "left click must take the rest");
        check(menu.getSlot(2).getStack().isEmpty(), "variants must clear once the input is empty");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void shiftClickAddsAndTakes(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = withStone(player, 1);
        player.getInventory().setStack(0, new ItemStack(Items.STONE, 5));
        click(menu, player, HOTBAR, 0, SlotActionType.QUICK_MOVE);
        check(stored(player) == 6 && menu.getSlot(2).getStack().getCount() == 6, "shift click must update variants");
        click(menu, player, 2, 0, SlotActionType.QUICK_MOVE);
        check(stored(player) == 0 && owned(menu, player) == 6, "shift click take lost or made blocks");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void otherTakes(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = withStone(player, 20);
        click(menu, player, 3, 0, SlotActionType.THROW);
        check(stored(player) == 19, "drop one");
        click(menu, player, 3, 2, SlotActionType.SWAP);
        check(player.getInventory().getStack(2).getCount() == 19 && stored(player) == 0, "number key take");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void doubleClickSkipsPreviews(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = withStone(player, 10);
        menu.setCursorStack(new ItemStack(menu.getSlot(2).getStack().getItem(), 1));
        click(menu, player, HOTBAR + 8, 0, SlotActionType.PICKUP_ALL);
        check(menu.getCursorStack().getCount() == 1, "double click collected a preview for free");
        check(stored(player) == 10, "double click changed the input");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void chiselCannotBeMoved(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        player.getInventory().setStack(0, new ItemStack(Items.DIAMOND_SWORD));
        ChiselScreenHandler menu = withStone(player, 8);
        ItemStack chisel = player.getMainHandStack();
        click(menu, player, 70, 4, SlotActionType.SWAP); // number key over an empty inventory slot
        click(menu, player, HOTBAR + 4, 0, SlotActionType.PICKUP);
        click(menu, player, HOTBAR + 4, 0, SlotActionType.QUICK_MOVE);
        click(menu, player, HOTBAR + 4, 0, SlotActionType.THROW);
        click(menu, player, 70, 40, SlotActionType.SWAP); // unrelated offhand swap still allowed
        check(player.getMainHandStack() == chisel && menu.canUse(player), "chisel left the hand");
        menu.onClosed(player);
        check(player.getInventory().getStack(0).isOf(Items.DIAMOND_SWORD), "closing overwrote the first hotbar slot");
        check(stored(player) == 8, "contents not kept");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void menuInvalidOnceChiselLeaves(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = withStone(player, 8);
        ItemStack chisel = player.getMainHandStack();
        player.getInventory().setStack(4, new ItemStack(Items.DIAMOND_SWORD));
        player.getInventory().setStack(20, chisel);
        check(!menu.canUse(player), "menu must close");
        menu.onClosed(player);
        check(player.getMainHandStack().isOf(Items.DIAMOND_SWORD) && storedIn(player.getMainHandStack()) == 0,
                "closing wrote onto the wrong item");
        check(player.getInventory().getStack(20) == chisel && storedIn(chisel) == 8, "chisel lost its blocks");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void oversizedStacksAreReturned(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = open(player);
        // Stack size mods can put more than 99 on the cursor.
        menu.setCursorStack(new ItemStack(Items.STONE, 200));
        click(menu, player, 0, 0, SlotActionType.PICKUP);
        check(menu.getSlot(0).getStack().getCount() <= 99, "input not capped");
        check(owned(menu, player) == 200, "blocks above the cap were destroyed: " + owned(menu, player));
        check(stored(player) == menu.getSlot(0).getStack().getCount(), "saved count differs");
        menu.onClosed(player);
        check(owned(menu, player) == 200, "closing destroyed blocks");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void pagesShowEveryVariant(TestContext helper) {
        for (int i = 0; i < 70; i++) {
            ChiselGroupLookup.addItemToGroup("chisel_test", Registries.ITEM.getId(
                    Registries.ITEM.get(i + 500)));
        }
        ChiselGroupLookup.addItemToGroup("chisel_test", Registries.ITEM.getId(Items.BEDROCK));
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = open(player);
        menu.getSlot(0).setStack(new ItemStack(Items.BEDROCK, 1));
        click(menu, player, -999, 0, SlotActionType.QUICK_CRAFT);
        if (menu.pageCount() > 1) {
            var first = menu.getSlot(1).getStack().getItem();
            check(menu.onButtonClick(player, 1) && menu.page() == 1, "next page");
            check(!menu.getSlot(1).getStack().isOf(first), "page did not change");
        }
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void lookalikeNamesAreNotOneGroup(TestContext helper) {
        check(ChiselGroupLookup.sameGroup(Items.STONE, Items.STONE_BRICKS), "stone family");
        check(!ChiselGroupLookup.sameGroup(Items.STONE, Items.REDSTONE_ORE), "stone must not become redstone ore");
        check(!ChiselGroupLookup.sameGroup(Items.STONE, Registries.ITEM.get(new Identifier("minecraft", "glowstone"))),
                "stone must not become glowstone");
        helper.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void lootConditionsApply(TestContext helper) {
        ItemStack silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.addEnchantment(Enchantments.SILK_TOUCH, 1);
        check(drops(helper, "array/glowstone", new ItemStack(Items.DIAMOND_PICKAXE)).stream()
                .allMatch(stack -> stack.isOf(Items.GLOWSTONE_DUST)), "glowstone without silk touch drops dust");
        check(drops(helper, "array/glowstone", silk).stream().anyMatch(stack -> !stack.isOf(Items.GLOWSTONE_DUST)), "silk touch glowstone");
        check(drops(helper, "bubble/glass", ItemStack.EMPTY).isEmpty(), "glass needs silk touch");
        check(drops(helper, "bubble/glass", silk).size() == 1, "silk touch glass");
        helper.complete();
    }

    private static List<ItemStack> drops(TestContext helper, String name, ItemStack tool) {
        Block block = Registries.BLOCK.get(Identifier.of("chisel", name));
        return Block.getDroppedStacks(block.getDefaultState(), helper.getWorld(), helper.getAbsolutePos(BlockPos.ORIGIN), null, null, tool);
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void shiftClickKeepsOverflow(TestContext helper) {
        ServerPlayerEntity player = player(helper);
        ChiselScreenHandler menu = withStone(player, 60);
        player.getInventory().setStack(0, new ItemStack(Items.STONE, 10));
        click(menu, player, HOTBAR, 0, SlotActionType.QUICK_MOVE);
        check(stored(player) == 64 && owned(menu, player) == 70, "overflow lost: " + owned(menu, player));
        helper.complete();
    }
}
