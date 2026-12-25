package com.periut.chisel.inventory;

import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

public class InventoryUtil
{
    // Uses NBT system made by bundle

    public static NbtCompound createCompound(Inventory inventory)
    {
        NbtCompound nbtCompound = new NbtCompound();
        nbtCompound.put("Items", new NbtList());
        NbtList nbtList = nbtCompound.getList("Items", 10);

        ItemStack nbtCompound2 = inventory.getStack(0);
        NbtCompound itemStack = new NbtCompound();
        nbtCompound2.writeNbt(itemStack);
        nbtList.add(0, itemStack);

        return nbtCompound;
    }
}
