package dev.shardfusion;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

final class FusionScreen extends Screen {
    private static final int TOP = 66, ROW = 24;
    private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, GREEN = 0xFF55FF55,
            RED = 0xFFFF5555, GOLD = 0xFFFFAA00;
    private static final double[] TAXES = {1.25, 1.125, 1.1, 1.0};
    private static final long[] VOLUMES = {0, 100, 1000, 10000};
    private static final int[] COUNTS = {1, 10, 50, 100};
    private static int countIndex;
    private static String query = "";

    private String detail;                  // output shard id when showing all its recipes
    private List<Calc.Result> rows = List.of();
    private int scroll;
    private int seenVersion = -1;
    private Button back;

    FusionScreen() {
        super(Component.literal("Shard Fusion Profits"));
    }

    @Override
    protected void init() {
        Calc.Options o = ShardFusionMod.options;
        int w = (width - 20) / 4;
        toggle(0, 20, w, () -> o.instantBuy ? "Buy: instant" : "Buy: order", () -> o.instantBuy = !o.instantBuy);
        toggle(1, 20, w, () -> o.sellOffer ? "Sell: offer" : "Sell: instant", () -> o.sellOffer = !o.sellOffer);
        toggle(2, 20, w, () -> "Sort: " + o.sort.name().toLowerCase(Locale.ROOT),
                () -> o.sort = Calc.Sort.values()[(o.sort.ordinal() + 1) % 3]);
        toggle(3, 20, w, () -> "Fusions: " + COUNTS[countIndex], () -> countIndex = (countIndex + 1) % COUNTS.length);
        toggle(0, 42, w, () -> "Tax: " + o.taxPercent + "%", () -> o.taxPercent = next(TAXES, o.taxPercent));
        toggle(1, 42, w, () -> "Min sales: " + Calc.coins(o.minWeekly), () -> o.minWeekly = next(VOLUMES, o.minWeekly));

        EditBox search = new EditBox(font, 10 + 2 * w + 1, 43, w - 2, 18, Component.literal("Search"));
        search.setValue(query);
        search.setHint(Component.literal("Search shard..."));
        search.setResponder(s -> { query = s; scroll = 0; recompute(); });
        addRenderableWidget(search);

        addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> ShardFusionMod.refresh())
                .pos(10 + 3 * w, 42).size((w - 2) / 2, 20).build());
        back = addRenderableWidget(Button.builder(Component.literal("Back"), b -> { detail = null; scroll = 0; recompute(); })
                .pos(10 + 3 * w + w / 2, 42).size((w - 2) / 2, 20).build());

        if (System.currentTimeMillis() - ShardFusionMod.lastFetch > 60_000) ShardFusionMod.refresh();
        recompute();
    }

    private void toggle(int column, int y, int w, Supplier<String> label, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label.get()), b -> {
            action.run();
            b.setMessage(Component.literal(label.get()));
            scroll = 0;
            recompute();
        }).pos(10 + column * w, y).size(w - 2, 20).build());
    }

    private static double next(double[] values, double current) {
        for (int i = 0; i < values.length; i++) if (values[i] == current) return values[(i + 1) % values.length];
        return values[0];
    }

    private static long next(long[] values, long current) {
        for (int i = 0; i < values.length; i++) if (values[i] == current) return values[(i + 1) % values.length];
        return values[0];
    }

    private void recompute() {
        seenVersion = ShardFusionMod.version;
        Calc calc = ShardFusionMod.calc;
        List<Calc.Result> list = detail == null
                ? calc.best(ShardFusionMod.prices, ShardFusionMod.options)
                : calc.allFor(detail, ShardFusionMod.prices, ShardFusionMod.options);
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            list = list.stream().filter(r -> name(r.recipe().output()).contains(q)
                    || name(r.recipe().first()).contains(q) || name(r.recipe().second()).contains(q)).toList();
        }
        rows = list;
        scroll = Math.min(scroll, Math.max(0, rows.size() - visible()));
        if (back != null) back.active = detail != null;
    }

    private static String name(String id) {
        return ShardFusionMod.calc.shards.get(id).name().toLowerCase(Locale.ROOT);
    }

    private int visible() {
        return Math.max(1, (height - TOP - 14) / ROW);
    }

    private int rowAt(double mouseY) {
        if (mouseY < TOP) return -1;
        int slot = (int) ((mouseY - TOP) / ROW);
        int index = scroll + slot;
        return slot < visible() && index < rows.size() ? index : -1;
    }

    @Override
    public void tick() {
        if (System.currentTimeMillis() - ShardFusionMod.lastFetch > 60_000) ShardFusionMod.refresh();
        if (seenVersion != ShardFusionMod.version) recompute();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, rows.size() - visible());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY) * 2));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.fill(6, TOP - 2, width - 6, height - 12, 0xB0000000);
        g.centeredText(font, title, width / 2, 7, GOLD);

        String status = ShardFusionMod.status;
        long age = (System.currentTimeMillis() - ShardFusionMod.lastFetch) / 1000;
        g.text(font, status != null ? status : rows.size() + " results - prices " + age + "s old - click a row for all recipes",
                10, height - 10, status != null ? GOLD : GRAY, true);

        int hovered = rowAt(mouseY);
        int count = COUNTS[countIndex];
        for (int i = scroll; i < rows.size() && i < scroll + visible(); i++) {
            Calc.Result r = rows.get(i);
            int y = TOP + (i - scroll) * ROW;
            if (i == hovered) g.fill(6, y - 1, width - 6, y + ROW - 2, 0x40FFFFFF);
            Calc.Shard out = shard(r.recipe().output()), a = shard(r.recipe().first()), b = shard(r.recipe().second());

            g.text(font, "#" + (i + 1) + " " + out.name() + " x" + r.recipe().quantity() * count, 10, y + 2, WHITE, true);
            String profit = (r.profit() >= 0 ? "+" : "") + Calc.coins(r.profit() * count)
                    + String.format(Locale.ROOT, " (%.0f%%)", r.roi());
            g.text(font, profit, width - 10 - font.width(profit), y + 2, r.profit() >= 0 ? GREEN : RED, true);

            String line = a.fuseAmount() * count + "x " + a.name() + " + " + b.fuseAmount() * count + "x " + b.name();
            String cost = "Cost " + Calc.coins(r.cost() * count);
            g.text(font, font.plainSubstrByWidth(line, width - 30 - font.width(cost)), 10, y + 13, GRAY, true);
            g.text(font, cost, width - 10 - font.width(cost), y + 13, GOLD, true);
        }

        if (hovered >= 0) {
            Calc.Result r = rows.get(hovered);
            Calc.Shard a = shard(r.recipe().first()), b = shard(r.recipe().second());
            String text = buyLine(a, r.priceA(), count) + " | " + buyLine(b, r.priceB(), count)
                    + " | After tax: " + Calc.coins(r.revenue() * count)
                    + " | Weekly sales: " + Calc.coins(r.weeklyBought());
            g.setTooltipForNextFrame(font, font.split(Component.literal(text), 220), mouseX, mouseY);
        }
    }

    private static String buyLine(Calc.Shard s, double unit, int count) {
        int amount = s.fuseAmount() * count;
        return "Buy " + amount + "x " + s.name() + " @ " + Calc.coins(unit) + " = " + Calc.coins(unit * amount);
    }

    private static Calc.Shard shard(String id) {
        return ShardFusionMod.calc.shards.get(id);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        int index = rowAt(event.y());
        if (index >= 0 && event.button() == 0 && detail == null) {
            detail = rows.get(index).recipe().output();
            query = "";
            scroll = 0;
            rebuildWidgets();
            return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
