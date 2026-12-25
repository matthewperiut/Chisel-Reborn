package com.periut.chisel.gui;

import com.periut.chisel.Chisel;
import com.periut.chisel.block.ChiselGroupLookup;
import com.periut.chisel.item.ChiselItem;
import com.periut.cryonicconfig.CryonicConfig;
import java.util.List;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BundleContentsComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Slot 0 holds the player's blocks. Slots 1-60 only preview the variants of slot 0; taking from one
 * converts that many blocks. The blocks are written to the chisel after every change, so the
 * item is never out of date, no matter how the menu ends.
 */
public class ChiselScreenHandler extends ScreenHandler {
    public static final int PAGE_SIZE = 60;
    private static final int CHISEL_SLOTS = 1 + PAGE_SIZE;
    // Stacks above 99 cannot be saved. The input slot refuses more, so stack size mods keep the rest.
    private static final int INPUT_CAP = 99;

    private final SimpleInventory inventory = new SimpleInventory(CHISEL_SLOTS);
    private final Property page = Property.create();
    private final PlayerEntity player;
    private final ItemStack chisel;

    public ChiselScreenHandler(int syncId, PlayerInventory playerInventory) {
        super(Chisel.CHISEL_SCREEN_HANDLER.get(), syncId);
        this.player = playerInventory.player;
        this.chisel = player.getMainHandStack();
        addProperty(page);

        BundleContentsComponent stored = chisel.get(DataComponentTypes.BUNDLE_CONTENTS);
        if (stored != null && !stored.isEmpty()) {
            inventory.setStack(0, stored.iterate().iterator().next().copy());
        }

        boolean compact = CryonicConfig.getConfig("chisel").getBoolean("compact_chisel_gui", false);
        addSlot(compact ? new SlotChiselInput(inventory, 8, 145)
                : ((BigSlot) new SlotChiselInput(inventory, 24, 24)).setBigSlot(true));
        for (int x = 0; x < 10; x++) {
            for (int y = 0; y < 6; y++) {
                addSlot(new SlotChiselOutput(inventory, 1 + x + 10 * y,
                        compact ? 8 + 18 * x : 62 + 18 * x, compact ? 15 + 18 * y : 8 + 18 * y));
            }
        }
        int left = compact ? 26 : 71;
        for (int x = 0; x < 9; x++) {
            for (int y = 0; y < 3; y++) {
                addSlot(new Slot(playerInventory, 9 + x + 9 * y, left + 18 * x, (compact ? 127 : 120) + 18 * y));
            }
        }
        for (int x = 0; x < 9; x++) {
            addSlot(new Slot(playerInventory, x, left + 18 * x, compact ? 185 : 178));
        }

        populate();
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        // Close as soon as the chisel this menu belongs to leaves the hand, however that happened.
        return player.getEntityWorld().isClient() || (player.getMainHandStack() == chisel && chisel.getItem() instanceof ChiselItem);
    }

    @Override
    public boolean canInsertIntoSlot(ItemStack stack, Slot slot) {
        return !(slot instanceof SlotChiselOutput);
    }

    @Override
    public void onSlotClick(int slotIndex, int button, SlotActionType action, PlayerEntity player) {
        if (movesChisel(slotIndex, button, action)) {
            return;
        }
        boolean output = slotIndex >= 1 && slotIndex < CHISEL_SLOTS
                && action != SlotActionType.QUICK_CRAFT && action != SlotActionType.PICKUP_ALL && action != SlotActionType.CLONE;
        ItemStack before = inventory.getStack(0).copy();
        if (output) {
            takeOutput(slots.get(slotIndex).getStack().getItem(), button, action, player);
        } else {
            super.onSlotClick(slotIndex, button, action, player);
        }
        sync();
        if (output && !ItemStack.areEqual(before, inventory.getStack(0))) {
            ChiselItem.chiselSound(player.getEntityWorld(), player.getBlockPos());
        }
    }

    private boolean movesChisel(int slotIndex, int button, SlotActionType action) {
        if (slotIndex >= 0 && slotIndex < slots.size() && slots.get(slotIndex).getStack().getItem() instanceof ChiselItem) {
            return true;
        }
        boolean swapKey = action == SlotActionType.SWAP && (button >= 0 && button < 9 || button == PlayerInventory.OFF_HAND_SLOT);
        return swapKey && player.getInventory().getStack(button).getItem() instanceof ChiselItem;
    }

    private void takeOutput(Item item, int button, SlotActionType action, PlayerEntity player) {
        int available = inventory.getStack(0).getCount();
        ItemStack variant = new ItemStack(item);
        if (variant.isEmpty() || available == 0) {
            return;
        }
        int max = maxStack(variant);
        switch (action) {
            case PICKUP -> {
                ItemStack carried = getCursorStack();
                int wanted = button == 1 ? (available + 1) / 2 : available;
                if (carried.isEmpty()) {
                    setCursorStack(variant.copyWithCount(takeInput(Math.min(wanted, max))));
                } else if (ItemStack.areItemsAndComponentsEqual(carried, variant)) {
                    carried.increment(takeInput(Math.min(wanted, max - carried.getCount())));
                }
            }
            case QUICK_MOVE -> {
                ItemStack moving = variant.copyWithCount(available);
                insertItem(moving, CHISEL_SLOTS, slots.size(), true);
                takeInput(available - moving.getCount());
            }
            case SWAP -> {
                if (player.getInventory().getStack(button).isEmpty()) {
                    player.getInventory().setStack(button, variant.copyWithCount(takeInput(max)));
                }
            }
            case THROW -> {
                if (getCursorStack().isEmpty()) {
                    player.dropItem(variant.copyWithCount(takeInput(button == 0 ? 1 : max)), true);
                }
            }
            default -> {
            }
        }
    }

    private int takeInput(int amount) {
        ItemStack stack = inventory.getStack(0);
        int taken = Math.max(0, Math.min(amount, stack.getCount()));
        stack.decrement(taken);
        return taken;
    }

    // Shift click on the input or the player inventory. Outputs are handled in onSlotClick().
    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        if (index >= 1 && index < CHISEL_SLOTS) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        ItemStack stack = slot.getStack();
        if (stack.isEmpty() || stack.getItem() instanceof ChiselItem) {
            return ItemStack.EMPTY;
        }
        ItemStack original = stack.copy();
        boolean moved = index == 0
                ? insertItem(stack, CHISEL_SLOTS, slots.size(), true)
                : insertItem(stack, 0, 1, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setStack(ItemStack.EMPTY);
        } else {
            slot.markDirty();
        }
        return original;
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int button) {
        int pages = pageCount();
        if (pages < 2 || button < 0 || button > 1) {
            return false;
        }
        page.set(Math.floorMod(page.get() + (button == 0 ? -1 : 1), pages));
        populate();
        return true;
    }

    public int page() {
        return page.get();
    }

    public int pageCount() {
        return Math.max(1, (variants().size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private List<Item> variants() {
        Item item = inventory.getStack(0).getItem();
        return item instanceof BlockItem ? ChiselGroupLookup.getBlocksInGroup(item) : List.of();
    }

    private void populate() {
        List<Item> variants = variants();
        if (page.get() * PAGE_SIZE >= variants.size()) {
            page.set(0);
        }
        int count = inventory.getStack(0).getCount();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page.get() * PAGE_SIZE + i;
            inventory.setStack(1 + i, index < variants.size() ? new ItemStack(variants.get(index), count) : ItemStack.EMPTY);
        }
    }

    private void sync() {
        populate();
        save();
    }

    private void save() {
        if (!(chisel.getItem() instanceof ChiselItem)) {
            return;
        }
        ItemStack stack = inventory.getStack(0);
        if (stack.isEmpty()) {
            chisel.remove(DataComponentTypes.BUNDLE_CONTENTS);
        } else {
            chisel.set(DataComponentTypes.BUNDLE_CONTENTS, new BundleContentsComponent(List.of(stack.copy())));
        }
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        sync();
    }

    private static int maxStack(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.MAX_STACK_SIZE, 64);
    }

    public static class SlotChiselInput extends Slot {
        SlotChiselInput(SimpleInventory inventory, int x, int y) {
            super(inventory, 0, x, y);
        }

        @Override
        public int getMaxItemCount() {
            return INPUT_CAP;
        }
    }

    private static class SlotChiselOutput extends Slot {
        SlotChiselOutput(SimpleInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean canInsert(ItemStack stack) {
            return false;
        }
    }
}
