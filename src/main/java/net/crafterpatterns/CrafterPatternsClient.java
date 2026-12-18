package net.crafterpatterns;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.CrafterScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.c2s.play.SlotChangedStateC2SPacket;
import net.minecraft.screen.CrafterScreenHandler;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class CrafterPatternsClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("crafterpatterns");

    private static final int GUI_WIDTH = 176;
    private static final int PANEL_W = 104;
    private static final int PER_PAGE = 6;

    private static boolean panelOpen = false;
    private static int page = 0;

    @Override
    public void onInitializeClient() {
        PatternManager.load();
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof CrafterScreen crafter) {
                buildUi(crafter, w);
            }
        });
    }

    private static void refresh(CrafterScreen screen) {
        MinecraftClient mc = MinecraftClient.getInstance();
        // Deferred so we never rebuild widgets in the middle of a click event.
        mc.execute(() -> {
            if (mc.currentScreen == screen) {
                screen.resize(mc, screen.width, screen.height);
            }
        });
    }

    private static void buildUi(CrafterScreen screen, int screenWidth) {
        int guiLeft = (screenWidth - GUI_WIDTH) / 2;
        int x = guiLeft + GUI_WIDTH + 4;
        if (x + PANEL_W > screenWidth - 2) x = guiLeft - 4 - PANEL_W; // no room on the right -> put on the left
        if (x < 2) x = 2;

        List<ClickableWidget> widgets = Screens.getButtons(screen);

        widgets.add(ButtonWidget.builder(
                        Text.literal(panelOpen ? "Patterns \u25C2" : "Patterns \u25B8"),
                        b -> { panelOpen = !panelOpen; refresh(screen); })
                .dimensions(x, 4, PANEL_W, 20)
                .build());

        if (!panelOpen) return;

        List<PatternManager.Pattern> all = PatternManager.all();
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));

        int y = 26;
        int start = page * PER_PAGE;
        int end = Math.min(all.size(), start + PER_PAGE);
        for (int i = start; i < end; i++) {
            PatternManager.Pattern p = all.get(i);
            int bw = p.builtin ? PANEL_W : PANEL_W - 20;
            widgets.add(ButtonWidget.builder(Text.literal(p.name), b -> applyPattern(screen, p))
                    .dimensions(x, y, bw, 20)
                    .tooltip(Tooltip.of(p.preview()))
                    .build());
            if (!p.builtin) {
                widgets.add(ButtonWidget.builder(Text.literal("x"), b -> {
                            PatternManager.removeCustom(p);
                            refresh(screen);
                        })
                        .dimensions(x + bw + 2, y, 18, 20)
                        .tooltip(Tooltip.of(Text.literal("Delete this custom pattern")))
                        .build());
            }
            y += 22;
        }

        y = 26 + PER_PAGE * 22;

        ButtonWidget prev = ButtonWidget.builder(Text.literal("<"), b -> { page--; refresh(screen); })
                .dimensions(x, y, 20, 20).build();
        prev.active = page > 0;
        ButtonWidget label = ButtonWidget.builder(Text.literal((page + 1) + " / " + pages), b -> {})
                .dimensions(x + 22, y, PANEL_W - 44, 20).build();
        label.active = false;
        ButtonWidget next = ButtonWidget.builder(Text.literal(">"), b -> { page++; refresh(screen); })
                .dimensions(x + PANEL_W - 20, y, 20, 20).build();
        next.active = page < pages - 1;
        widgets.add(prev);
        widgets.add(label);
        widgets.add(next);

        y += 22;
        widgets.add(ButtonWidget.builder(Text.literal("Save current"), b -> {
                    CrafterScreenHandler h = screen.getScreenHandler();
                    boolean[] mask = new boolean[9];
                    for (int i = 0; i < 9; i++) mask[i] = h.isSlotDisabled(i);
                    PatternManager.addCustom(mask);
                    page = Integer.MAX_VALUE; // jump to last page, clamped on rebuild
                    refresh(screen);
                })
                .dimensions(x, y, PANEL_W, 20)
                .tooltip(Tooltip.of(Text.literal("Save the slots you have disabled right now as a new custom pattern")))
                .build());
    }

    private static void applyPattern(CrafterScreen screen, PatternManager.Pattern pattern) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayNetworkHandler net = mc.getNetworkHandler();
        if (mc.player == null || net == null || mc.player.isSpectator()) return;

        CrafterScreenHandler handler = screen.getScreenHandler();
        int skipped = 0;
        for (int i = 0; i < 9; i++) {
            boolean wantDisabled = pattern.isDisabled(i);
            if (wantDisabled == handler.isSlotDisabled(i)) continue;
            // Same rule as vanilla: a slot that holds an item can't be disabled.
            if (wantDisabled && handler.getSlot(i).hasStack()) {
                skipped++;
                continue;
            }
            handler.setSlotEnabled(i, !wantDisabled);
            net.sendPacket(new SlotChangedStateC2SPacket(i, handler.syncId, !wantDisabled));
        }
        if (skipped > 0) {
            mc.player.sendMessage(Text.literal("Crafter Patterns: skipped " + skipped
                    + " slot(s) that contain items. Empty them and click the pattern again."), true);
        }
    }
}
