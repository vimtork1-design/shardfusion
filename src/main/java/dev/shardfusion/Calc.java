package dev.shardfusion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure profit logic. No Minecraft imports, so it can be tested on its own. */
public final class Calc {
    public record Shard(String name, String rarity, int fuseAmount, String bazaarId) {}
    public record Recipe(String output, int quantity, String first, String second) {}
    /** cheapest sell offer, highest buy order (0 = none), units instant-bought in the last week */
    public record Price(double offer, double order, long weeklyBought) {}
    public record Result(Recipe recipe, double priceA, double priceB, double cost, double revenue,
                         double profit, double roi, long weeklyBought) {}

    public enum Sort { PROFIT, ROI, COST }

    public static final class Options {
        public boolean instantBuy = true;   // false = price inputs as buy orders
        public boolean sellOffer = true;    // false = price output as instant sell
        public double taxPercent = 1.25;
        public long minWeekly = 100;
        public Sort sort = Sort.PROFIT;
    }

    public final Map<String, Shard> shards = new HashMap<>();
    public final List<Recipe> recipes = new ArrayList<>();

    public static Calc load(Reader reader) {
        Calc calc = new Calc();
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("shards").entrySet()) {
            JsonObject s = e.getValue().getAsJsonObject();
            calc.shards.put(e.getKey(), new Shard(s.get("name").getAsString(), s.get("rarity").getAsString(),
                    s.get("fuse_amount").getAsInt(), s.get("internal_id").getAsString()));
        }
        for (Map.Entry<String, JsonElement> out : root.getAsJsonObject("recipes").entrySet()) {
            for (Map.Entry<String, JsonElement> qty : out.getValue().getAsJsonObject().entrySet()) {
                for (JsonElement pair : qty.getValue().getAsJsonArray()) {
                    JsonArray p = pair.getAsJsonArray();
                    calc.recipes.add(new Recipe(out.getKey(), Integer.parseInt(qty.getKey()),
                            p.get(0).getAsString(), p.get(1).getAsString()));
                }
            }
        }
        return calc;
    }

    public static Map<String, Price> parseBazaar(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.get("success").getAsBoolean()) throw new IllegalStateException("Bazaar API returned an error");
        Map<String, Price> prices = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("products").entrySet()) {
            if (!e.getKey().startsWith("SHARD_")) continue;
            JsonObject p = e.getValue().getAsJsonObject();
            // Hypixel names these from the taker's side: buy_summary = sell offers, sell_summary = buy orders.
            prices.put(e.getKey(), new Price(top(p, "buy_summary"), top(p, "sell_summary"),
                    p.getAsJsonObject("quick_status").get("buyMovingWeek").getAsLong()));
        }
        return prices;
    }

    private static double top(JsonObject product, String key) {
        JsonArray a = product.getAsJsonArray(key);
        return a.isEmpty() ? 0 : a.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble();
    }

    private Result evaluate(Recipe r, Map<String, Price> prices, Options o) {
        Shard a = shards.get(r.first()), b = shards.get(r.second()), out = shards.get(r.output());
        if (a == null || b == null || out == null) return null;
        Price pa = prices.get(a.bazaarId()), pb = prices.get(b.bazaarId()), po = prices.get(out.bazaarId());
        if (pa == null || pb == null || po == null) return null;
        double ua = o.instantBuy ? pa.offer() : pa.order();
        double ub = o.instantBuy ? pb.offer() : pb.order();
        double sale = o.sellOffer ? po.offer() : po.order();
        if (ua <= 0 || ub <= 0 || sale <= 0 || po.weeklyBought() < o.minWeekly) return null;
        double cost = ua * a.fuseAmount() + ub * b.fuseAmount();
        double revenue = sale * r.quantity() * (1 - o.taxPercent / 100);
        double profit = revenue - cost;
        return new Result(r, ua, ub, cost, revenue, profit, profit / cost * 100, po.weeklyBought());
    }

    /** The most profitable recipe for each output shard, sorted. */
    public List<Result> best(Map<String, Price> prices, Options o) {
        Map<String, Result> byOutput = new HashMap<>();
        for (Recipe r : recipes) {
            Result x = evaluate(r, prices, o);
            if (x != null) byOutput.merge(r.output(), x, (p, q) -> q.profit() > p.profit() ? q : p);
        }
        return sorted(new ArrayList<>(byOutput.values()), o);
    }

    /** Every recipe for one output shard, sorted. */
    public List<Result> allFor(String output, Map<String, Price> prices, Options o) {
        List<Result> list = new ArrayList<>();
        for (Recipe r : recipes) {
            if (!r.output().equals(output)) continue;
            Result x = evaluate(r, prices, o);
            if (x != null) list.add(x);
        }
        return sorted(list, o);
    }

    private static List<Result> sorted(List<Result> list, Options o) {
        Comparator<Result> c = switch (o.sort) {
            case PROFIT -> Comparator.comparingDouble(Result::profit).reversed();
            case ROI -> Comparator.comparingDouble(Result::roi).reversed();
            case COST -> Comparator.comparingDouble(Result::cost);
        };
        // The cheapest-first view only makes sense for fusions that make money.
        if (o.sort == Sort.COST) list.removeIf(r -> r.profit() <= 0);
        list.sort(c);
        return list;
    }

    public static String coins(double v) {
        String sign = v < 0 ? "-" : "";
        double n = Math.abs(v);
        if (n >= 1e9) return sign + String.format(Locale.ROOT, "%.2fB", n / 1e9);
        if (n >= 1e6) return sign + String.format(Locale.ROOT, "%.2fM", n / 1e6);
        if (n >= 1e3) return sign + String.format(Locale.ROOT, "%.1fk", n / 1e3);
        return sign + String.format(Locale.ROOT, "%.0f", n);
    }
}
