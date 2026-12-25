package com.periut.chisel.gui;

import com.periut.chisel.Chisel;
import com.periut.cryonicconfig.CryonicConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public class ChiselScreen extends AbstractContainerScreen<ChiselScreenHandler> {
    private final boolean compactTexture;
    public static final Identifier OLD_TEXTURE = Identifier.fromNamespaceAndPath(Chisel.MOD_ID, "textures/chiselfabricgui.png");
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Chisel.MOD_ID, "textures/chisel2gui.png");
    public static final int OLD_TEXTURE_WIDTH = 194;
    public static final int OLD_TEXTURE_HEIGHT = 209;
    public static final int TEXTURE_WIDTH = 248;
    public static final int TEXTURE_HEIGHT = 202;

    private Button previousPage;
    private Button nextPage;

    public ChiselScreen(ChiselScreenHandler handler, Inventory inventory, Component title) {
        super(handler, inventory, title,
                isCompact() ? OLD_TEXTURE_WIDTH : TEXTURE_WIDTH,
                isCompact() ? OLD_TEXTURE_HEIGHT : TEXTURE_HEIGHT);
        this.compactTexture = isCompact();
        if (compactTexture) {
            this.titleLabelY = 5;
        } else {
            this.titleLabelX = 18;
            this.titleLabelY = 62;
        }
    }

    private static boolean isCompact() {
        return CryonicConfig.getConfig("chisel").getBoolean("compact_chisel_gui", false);
    }

    @Override
    protected void init() {
        super.init();
        if (compactTexture) {
            titleLabelX = (imageWidth - font.width(title)) / 2;
        }
        int y = topPos + (compactTexture ? 2 : 90);
        previousPage = addRenderableWidget(Button.builder(Component.literal("<"), b -> turnPage(0))
                .bounds(leftPos + (compactTexture ? imageWidth - 34 : 14), y, 12, 12).build());
        nextPage = addRenderableWidget(Button.builder(Component.literal(">"), b -> turnPage(1))
                .bounds(leftPos + (compactTexture ? imageWidth - 20 : 40), y, 12, 12).build());
        showPageButtons();
    }

    @Override
    protected void containerTick() {
        showPageButtons();
    }

    private void showPageButtons() {
        boolean paged = menu.pageCount() > 1;
        previousPage.setVisible(paged);
        nextPage.setVisible(paged);
    }

    private void turnPage(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && menu.pageCount() > 1) {
            turnPage(scrollY > 0 ? 0 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor) {
        super.extractBackground(extractor);
        Identifier texture = compactTexture ? OLD_TEXTURE : TEXTURE;
        extractor.blit(GuiPipeline.TEXTURED, texture, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, 256, 256);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor) {
        extractor.text(font, title, titleLabelX, titleLabelY, 0xFF404040, false);
        if (menu.pageCount() > 1) {
            String label = (menu.page() + 1) + "/" + menu.pageCount();
            if (compactTexture) {
                extractor.text(font, label, imageWidth - 38 - font.width(label), 5, 0xFF404040, false);
            } else {
                extractor.text(font, label, 33 - font.width(label) / 2, 105, 0xFF404040, false);
            }
        }
    }

    // Vanilla builds one 18x18 widget per slot; the input slot is drawn at twice that size.
    @Override
    protected void updateSlotWidgets() {
        List<SlotWidget> widgets = new ArrayList<>();
        for (Slot slot : menu.slots) {
            SlotWidget.TooltipProvider tooltip = SlotWidget.defaultTooltip(minecraft);
            widgets.add(!compactTexture && slot instanceof ChiselScreenHandler.SlotChiselInput
                    ? new BigSlotWidget(slot, minecraft, imageWidth, leftPos, topPos, tooltip)
                    : new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, tooltip));
        }
        setSlotWidgets(widgets);
    }

    private static class BigSlotWidget extends SlotWidget {
        BigSlotWidget(Slot slot, Minecraft minecraft, int containerWidth, int leftPos, int topPos, TooltipProvider tooltip) {
            super(slot, minecraft, containerWidth, leftPos, topPos, tooltip);
            setSize(34, 34);
            setY(topPos + slot.y - 9);
            updateX(leftPos);
        }

        @Override
        public void updateX(int leftPos) {
            setX(leftPos + slot().x - 9);
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor extractor) {
            int x = getX() + 1;
            int y = getY() + 1;
            extractor.pose().pushMatrix();
            extractor.pose().translate(x, y);
            extractor.pose().scale(2.0f, 2.0f);
            extractor.pose().translate(-x, -y);
            super.extractWidgetRenderState(extractor);
            extractor.pose().popMatrix();
        }
    }
}
