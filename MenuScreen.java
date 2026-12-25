package com.illusionary.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** All menu pages. Each button just runs an /illusionary command. */
public class MenuScreen extends Screen {
    private record Entry(String label, String command, String page) {}

    private final String page;
    private final String status;

    public MenuScreen(String page, String status) {
        super(Component.literal("ILLUSIONARY"));
        this.page = page;
        this.status = status;
    }

    private static Entry go(String label, String page) { return new Entry(label, null, page); }
    private static Entry run(String label, String command) { return new Entry(label, "illusionary " + command, null); }

    private List<Entry> entries() {
        List<Entry> e = new ArrayList<>();
        switch (page) {
            case "eye" -> e.addAll(List.of(run("Toggle eye", "eye toggle"), run("Fire beam", "use eye"),
                    run("Target: nearest", "eye target nearest"), run("Target: looked at", "eye target looked_at"),
                    run("Target: threats", "eye target threats"), run("Raise", "eye move 0.5 0"),
                    run("Lower", "eye move -0.5 0"), run("Shift left", "eye move 0 0.5"),
                    run("Shift right", "eye move 0 -0.5")));
            case "puppets" -> {
                e.addAll(List.of(run("Summon", "puppets summon"), run("Dismiss all", "puppets dismiss"),
                        run("Count +", "puppets more"), run("Count -", "puppets fewer"),
                        run("Follow", "puppets behavior follow"), run("Attack", "puppets behavior attack"),
                        run("Defend", "puppets behavior defend"), run("Circle", "puppets formation circle"),
                        run("Line", "puppets formation line"), run("Wings", "puppets formation wings")));
                for (int i = 1; i <= 6; i++) e.add(run("Dismiss #" + i, "puppets dismiss " + i));
            }
            case "illusions" -> e.addAll(List.of(run("False copies", "use reality"),
                    run("Distortion wave", "distort"), run("Dream floor", "arena")));
            case "abilities" -> e.addAll(List.of(run("Dream Eye [R]", "use eye"),
                    run("Geometric Rupture [G]", "use rupture"), run("Dream Puppets [V]", "use puppets"),
                    run("Orbit [B]", "use orbit"), run("Dreamscape [N]", "use dreamscape"),
                    run("False Reality [Y]", "use reality"), run("Dream State [U]", "use dreamstate")));
            case "dream" -> e.addAll(List.of(run("Activate Dream State", "use dreamstate"),
                    run("Toggle arena", "arena"), run("Toggle darkness", "toggle darkness")));
            case "effects" -> {
                for (String part : List.of("body", "eye", "puppets", "rings", "shards", "platform",
                        "particles", "sound", "animations")) {
                    e.add(run("Toggle " + part, "toggle " + part));
                }
                e.addAll(List.of(run("Intensity low", "intensity 0.5"), run("Intensity normal", "intensity 1"),
                        run("Intensity high", "intensity 2")));
            }
            default -> e.addAll(List.of(go("Dream Eye", "eye"), go("Puppets", "puppets"),
                    go("Illusions", "illusions"), go("Abilities", "abilities"),
                    go("Dream State", "dream"), go("Settings", "effects"),
                    run("Transform", "transform"), run("Deactivate", "deactivate")));
        }
        return e;
    }

    @Override
    protected void init() {
        List<Entry> list = entries();
        // two columns, three when there are many buttons so small windows still fit
        int cols = list.size() > 12 ? 3 : 2;
        int w = cols == 3 ? 100 : 140;
        int left = (width - (cols * w + (cols - 1) * 6)) / 2;
        int y = 52;
        for (int i = 0; i < list.size(); i++) {
            Entry entry = list.get(i);
            addRenderableWidget(Button.builder(Component.literal(entry.label()), b -> {
                if (entry.page() != null) minecraft.setScreen(new MenuScreen(entry.page(), status));
                else {
                    IllusionaryClient.command(entry.command());
                    onClose();
                }
            }).bounds(left + (i % cols) * (w + 6), y + (i / cols) * 22, w, 20).build());
        }
        int bottom = y + ((list.size() + cols - 1) / cols) * 22 + 6;
        addRenderableWidget(Button.builder(Component.literal(page.equals("main") ? "Close" : "Back"), b -> {
            if (page.equals("main")) onClose();
            else minecraft.setScreen(new MenuScreen("main", status));
        }).bounds(width / 2 - 60, bottom, 120, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, "ILLUSIONARY", width / 2, 14, 0xFF4FA8FF);
        g.drawCenteredString(font, "THE DREAM IS YOURS", width / 2, 26, 0xFFFFFFFF);
        g.drawCenteredString(font, status, width / 2, 38, 0xFF9FCBFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
