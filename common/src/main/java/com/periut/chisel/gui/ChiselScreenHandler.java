package com.periut.chisel.gui;

import com.periut.chisel.Chisel;
import com.periut.chisel.block.ChiselGroupLookup;
import com.periut.chisel.item.ChiselItem;
import com.periut.cryonicconfig.CryonicConfig;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;

/**
 * Slot 0 holds the player's blocks. Slots 1-60 only preview the variants of slot 0; taking from one
 * converts that many blocks. The blocks are written to the chisel after every change, so the
 * item is never out of date, no matter how the menu ends.
 */
public class ChiselScreenHandler extends AbstractContainerMenu {
    public static final int PAGE_SIZE = 60;
    private static final int CHISEL_SLOTS = 1 + PAGE_SIZE;
    // Stacks above 99 cannot be saved. The input slot refuses more, so stack size mods keep the rest.
    private static final int INPUT_CAP = 99;

    private final SimpleContainer inventory = new SimpleContainer(CHISEL_SLOTS);
    private final DataSlot page = DataSlot.standalone();
    private final Player player;
    private final ItemStack chisel;

    public ChiselScreenHandler(int syncId, Inventory playerInventory) {
        super(Chisel.CHISEL_SCREEN_HANDLER.get(), syncId);
        this.player = playerInventory.player;
        this.chisel = player.getMainHandItem();
        addDataSlot(page);

        BundleContents stored = chisel.get(DataComponents.BUNDLE_CONTENTS);
        if (stored != null) {
            stored.itemCopies().findFirst().ifPresent(stack -> inventory.setItem(0, stack));
        }

        boolean compact = CryonicConfig.getConfig("chisel").getBoolean("compact_chisel_gui", false);
        addSlot(compact ? new SlotChiselInput(inventory, 8, 145) : new SlotChiselInput(inventory, 24, 24));
        for (int x = 0; x < 10; x++) {
            for (int y = 0; y < 6; y++) {
                addSlot(new SlotChiselOutput(inventory, 1 + x + 10 * y,
                        compact ? 8 + 18 * x : 62 + 18 * x, compact ? 15 + 18 * y : 8 + 18 * y));
            }
        }
        int left = compact ? 26 : 71;
        for (int x = 0; x < 9; x++) {
            for (int y = 0; y < 3; y++) {
                addSlot(new Slot(playerInventory, 9 + x + 9 * y,
                        left + 18 * x, (compact ? 127 : 120) + 18 * y, Slot.Section.INVENTORY));
            }
        }
        for (int x = 0; x < 9; x++) {
            addSlot(new Slot(playerInventory, x, left + 18 * x, compact ? 185 : 178, Slot.Section.HOTBAR));
        }

        populate();
    }

    @Override
    public boolean stillValid(Player player) {
        // Close as soon as the chisel this menu belongs to leaves the hand, however that happened.
        return player.level().isClientSide() || (player.getMainHandItem() == chisel && chisel.getItem() instanceof ChiselItem);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !(slot instanceof SlotChiselOutput);
    }

    @Override
    public void clicked(int slotIndex, int button, ContainerInput input, Player player) {
        if (movesChisel(slotIndex, button, input)) {
            return;
        }
        boolean output = slotIndex >= 1 && slotIndex < CHISEL_SLOTS
                && input != ContainerInput.QUICK_CRAFT && input != ContainerInput.PICKUP_ALL && input != ContainerInput.CLONE;
        ItemStack before = inventory.getItem(0).copy();
        if (output) {
            takeOutput(slots.get(slotIndex).getItem().getItem(), button, input, player);
        } else {
            super.clicked(slotIndex, button, input, player);
        }
        sync();
        if (output && !ItemStack.matches(before, inventory.getItem(0))) {
            ChiselItem.chiselSound(player.level(), player.blockPosition());
        }
    }

    private boolean movesChisel(int slotIndex, int button, ContainerInput input) {
        if (slotIndex >= 0 && slotIndex < slots.size() && slots.get(slotIndex).getItem().getItem() instanceof ChiselItem) {
            return true;
        }
        boolean swapKey = input == ContainerInput.SWAP && (button >= 0 && button < 9 || button == Inventory.SLOT_OFFHAND);
        return swapKey && player.getInventory().getItem(button).getItem() instanceof ChiselItem;
    }

    private void takeOutput(Item item, int button, ContainerInput input, Player player) {
        int available = inventory.getItem(0).getCount();
        ItemStack variant = new ItemStack(item);
        if (variant.isEmpty() || available == 0) {
            return;
        }
        int max = maxStack(variant);
        switch (input) {
            case PICKUP -> {
                ItemStack carried = getCarried();
                int wanted = button == 1 ? (available + 1) / 2 : available;
                if (carried.isEmpty()) {
                    setCarried(variant.copyWithCount(takeInput(Math.min(wanted, max))));
                } else if (ItemStack.isSameItemSameComponents(carried, variant)) {
                    carried.grow(takeInput(Math.min(wanted, max - carried.getCount())));
                }
            }
            case QUICK_MOVE -> {
                ItemStack moving = variant.copyWithCount(available);
                moveItemStackTo(moving, CHISEL_SLOTS, slots.size(), true);
                takeInput(available - moving.getCount());
            }
            case SWAP -> {
                if (player.getInventory().getItem(button).isEmpty()) {
                    player.getInventory().setItem(button, variant.copyWithCount(takeInput(max)));
                }
            }
            case THROW -> {
                if (getCarried().isEmpty()) {
                    player.drop(variant.copyWithCount(takeInput(button == 0 ? 1 : max)), true, Prediction.PREDICTED);
                }
            }
            default -> {
            }
        }
    }

    private int takeInput(int amount) {
        ItemStack stack = inventory.getItem(0);
        int taken = Math.max(0, Math.min(amount, stack.getCount()));
        stack.shrink(taken);
        return taken;
    }

    // Shift click on the input or the player inventory. Outputs are handled in clicked().
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= 1 && index < CHISEL_SLOTS) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || stack.getItem() instanceof ChiselItem) {
            return ItemStack.EMPTY;
        }
        ItemStack original = stack.copy();
        boolean moved = index == 0
                ? moveItemStackTo(stack, CHISEL_SLOTS, slots.size(), true)
                : moveItemStackTo(stack, 0, 1, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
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
        Item item = inventory.getItem(0).getItem();
        return item instanceof BlockItem ? ChiselGroupLookup.getBlocksInGroup(item) : List.of();
    }

    private void populate() {
        List<Item> variants = variants();
        if (page.get() * PAGE_SIZE >= variants.size()) {
            page.set(0);
        }
        int count = inventory.getItem(0).getCount();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = page.get() * PAGE_SIZE + i;
            inventory.setItem(1 + i, index < variants.size() ? new ItemStack(variants.get(index), count) : ItemStack.EMPTY);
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
        ItemStack stack = inventory.getItem(0);
        if (stack.isEmpty()) {
            chisel.remove(DataComponents.BUNDLE_CONTENTS);
        } else {
            chisel.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(stack))));
        }
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        sync();
    }

    private static int maxStack(ItemStack stack) {
        return stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 64);
    }

    public static class SlotChiselInput extends Slot {
        SlotChiselInput(SimpleContainer inventory, int x, int y) {
            super(inventory, 0, x, y, Slot.Section.INPUT);
        }

        @Override
        public int getMaxStackSize() {
            return INPUT_CAP;
        }
    }

    private static class SlotChiselOutput extends Slot {
        SlotChiselOutput(SimpleContainer inventory, int index, int x, int y) {
            super(inventory, index, x, y, Slot.Section.RESULT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
