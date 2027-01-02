package kerosene.chatduel;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag anywhere to move the overlay. Esc saves. */
final class HudEditor extends Screen {
    private final ChatDuel mod;
    private double x, y;

    HudEditor(ChatDuel mod) {
        super(Component.literal("Chat Duel HUD"));
        this.mod = mod;
        this.x = mod.hudX;
        this.y = mod.hudY;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        x = Math.max(0, Math.min(width - 20, x + dx));
        y = Math.max(0, Math.min(height - 20, y + dy));
        mod.hudX = (int) x;
        mod.hudY = (int) y;
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Drag to move the Chat Duel overlay. Esc to save.", width / 2, height - 30, 0xFFFFFFFF);
        mod.draw(graphics, mod.sampleLines());
    }

    @Override
    public void onClose() {
        mod.savePosition();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
