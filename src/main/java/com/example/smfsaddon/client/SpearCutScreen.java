package com.example.smfsaddon.client;

import com.example.smfsaddon.dismember.GhostCut;
import com.example.smfsaddon.dismember.SpearCutSettings;
import com.example.smfsaddon.network.SpearCutConfigPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.math.BigDecimal;

public final class SpearCutScreen extends Screen {
    private final Screen parent;
    private final int slot;
    private final ItemStack original;
    private final SpearCutSettings previous;
    private final SpearCutPreview preview = new SpearCutPreview();
    private boolean free;
    private float azimuth;
    private float elevation;
    private int units;
    private String ratioText;
    private int panelWidth;
    private int panelLeft;
    private int previewTop;
    private int previewBottom;
    private TextFieldWidget ratio;
    private ButtonWidget randomButton;
    private ButtonWidget freeButton;
    private ButtonWidget applyButton;
    private boolean dragging;

    public SpearCutScreen(Screen parent, int slot, ItemStack stack) {
        super(label("", "Dismemberment"));
        this.parent = parent;
        this.slot = slot;
        original = stack.copy();
        previous = SpearCutSettings.read(stack);
        free = previous.free();
        azimuth = previous.azimuth();
        elevation = previous.elevation();
        units = previous.units();
        ratioText = GhostCut.percentText(units);
    }

    @Override
    protected void init() {
        int top = Math.max(8, height / 2 - 112);
        panelWidth = Math.min(250, width - 18);
        panelLeft = (width - panelWidth) / 2;
        previewTop = top + 41;
        previewBottom = Math.min(top + 153, height - 70);
        int half = (panelWidth - 4) / 2;
        randomButton = addDrawableChild(ButtonWidget.builder(label("random", "Random"), button -> select(false))
                .dimensions(panelLeft, top + 16, half, 20).build());
        freeButton = addDrawableChild(ButtonWidget.builder(label("free", "Free Cut"), button -> select(true))
                .dimensions(panelLeft + half + 4, top + 16, half, 20).build());
        ratio = addDrawableChild(new TextFieldWidget(textRenderer, width / 2 - 48, previewBottom + 21, 56, 18,
                label("ratio", "Cut percentage")));
        ratio.setMaxLength(7);
        ratio.setTextPredicate(text -> text.matches("[0-9.,%]*"));
        ratio.setText(ratioText);
        ratio.setChangedListener(text -> {
            ratioText = text;
            int parsed = parseRatio(text);
            if (parsed != 0) units = parsed;
            refreshControls();
        });
        ratio.setTooltip(Tooltip.of(label("range", "0.01% to 99.99%, up to two decimal places")));
        addDrawableChild(ButtonWidget.builder(label("back", "Back"), button -> close())
                .dimensions(panelLeft, previewBottom + 46, half, 20).build());
        applyButton = addDrawableChild(ButtonWidget.builder(label("apply", "Apply"), button -> save())
                .dimensions(panelLeft + half + 4, previewBottom + 46, half, 20).build());
        refreshControls();
    }

    private void select(boolean free) {
        this.free = free;
        if (!free) {
            ratio.setText(GhostCut.percentText(units));
            ratio.setFocused(false);
        }
        refreshControls();
    }

    private void refreshControls() {
        randomButton.active = free;
        freeButton.active = !free;
        ratio.setVisible(free);
        boolean valid = parseRatio(ratioText) != 0;
        ratio.setEditableColor(valid ? 0xFFFFFF : 0xFF7070);
        applyButton.active = (!free || valid) && sameStack();
    }

    private static int parseRatio(String input) {
        if (!input.matches("[0-9]{1,2}([.,][0-9]{1,2})?%?")) return 0;
        int parsed = new BigDecimal(input.replace(',', '.').replace("%", "")).movePointRight(2).intValueExact();
        return GhostCut.isFragment(parsed) ? parsed : 0;
    }

    private boolean sameStack() {
        return client != null && client.player != null && client.player.getInventory().selectedSlot == slot
                && ItemStack.areEqual(client.player.getMainHandStack(), original);
    }

    private void save() {
        if (!sameStack() || !ClientPlayNetworking.canSend(SpearCutConfigPacket.ID)) return;
        var next = new SpearCutSettings(free, azimuth, elevation, units);
        if ((free && parseRatio(ratioText) == 0) || !next.valid()) return;
        if (!next.equals(previous)) {
            var buf = PacketByteBufs.create();
            buf.writeByte(slot);
            buf.writeInt(Registries.ITEM.getRawId(original.getItem()));
            SpearCutConfigPacket.write(buf, previous);
            SpearCutConfigPacket.write(buf, next);
            ClientPlayNetworking.send(SpearCutConfigPacket.ID, buf);
        }
        close();
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        ratio.tick();
        refreshControls();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, previewTop - 41, 0xFFFFFF);
        context.fill(panelLeft, previewTop, panelLeft + panelWidth, previewBottom, 0xD51B2023);
        context.drawBorder(panelLeft, previewTop, panelWidth, previewBottom - previewTop, 0xFF465354);
        if (free) {
            var cut = new SpearCutSettings(true, azimuth, elevation, units).preset();
            if (preview.render(context, client.world, cut, width / 2, (previewTop + previewBottom) / 2,
                    previewBottom - previewTop)) {
                context.drawTextWithShadow(textRenderer, label("model", "Template"), panelLeft + 6, previewTop + 6, 0xB9C4C1);
            }
            if (!ratioText.endsWith("%")) {
                context.drawTextWithShadow(textRenderer, "%", width / 2 + 12, previewBottom + 26, SpearCutPreview.FIRST);
            }
            context.drawTextWithShadow(textRenderer, GhostCut.percentText(GhostCut.WHOLE - units) + "%", width / 2 + 37,
                    previewBottom + 26, SpearCutPreview.SECOND);
            context.fill(width / 2 - 59, previewBottom + 27, width / 2 - 53, previewBottom + 33, 0xFF000000 | SpearCutPreview.FIRST);
            context.fill(width / 2 + 28, previewBottom + 27, width / 2 + 34, previewBottom + 33, 0xFF000000 | SpearCutPreview.SECOND);
            int helpX = panelLeft + panelWidth - 13;
            context.drawTextWithShadow(textRenderer, "?", helpX, previewTop + 6, 0xB9C4C1);
            if (!dragging && mouseX >= helpX - 3 && mouseX < helpX + 9 && mouseY >= previewTop + 3 && mouseY < previewTop + 17) {
                context.drawTooltip(textRenderer, label("rotate", "Drag to rotate the cut plane"), mouseX, mouseY);
            }
        } else {
            context.drawCenteredTextWithShadow(textRenderer, label("random", "Random"), width / 2,
                    (previewTop + previewBottom) / 2 - 4, 0xC2D0CB);
        }
        if (!sameStack()) {
            context.drawCenteredTextWithShadow(textRenderer, label("changed", "The selected spear changed"), width / 2,
                    previewBottom + 6, 0xFF7070);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (free && button == 0 && isInPreview(mouseX, mouseY)) {
            dragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (!dragging || button != 0) return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        azimuth = MathHelper.wrapDegrees(azimuth + (float) deltaX * 1.6f);
        elevation = MathHelper.clamp(elevation - (float) deltaY * 1.6f, -90, 90);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean isInPreview(double mouseX, double mouseY) {
        return mouseX >= panelLeft && mouseX < panelLeft + panelWidth && mouseY >= previewTop && mouseY < previewBottom;
    }

    private static Text label(String suffix, String fallback) {
        return Text.translatableWithFallback("screen.smfsaddon.spear_cut" + (suffix.isEmpty() ? "" : "." + suffix), fallback);
    }
}
