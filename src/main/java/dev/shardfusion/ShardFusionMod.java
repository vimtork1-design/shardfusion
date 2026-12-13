package dev.shardfusion;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

public final class ShardFusionMod implements ClientModInitializer {
    static Calc calc;
    static final Calc.Options options = new Calc.Options();
    static volatile Map<String, Calc.Price> prices = Map.of();
    static volatile String status = "Loading prices...";
    static volatile long lastFetch;
    static volatile int version;            // bumps whenever prices change
    private static volatile boolean fetching;
    private static boolean openRequested;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Override
    public void onInitializeClient() {
        try (Reader r = new InputStreamReader(
                ShardFusionMod.class.getResourceAsStream("/assets/shardfusion/fusion-data.json"), StandardCharsets.UTF_8)) {
            calc = Calc.load(r);
        } catch (Exception e) {
            throw new IllegalStateException("Could not load fusion recipes", e);
        }
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> {
            for (String name : new String[] {"shardfusion", "sfu"}) {
                dispatcher.register(ClientCommands.literal(name).executes(c -> {
                    openRequested = true;   // opened next tick, after the chat screen has closed
                    return 1;
                }));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openRequested) {
                openRequested = false;
                client.gui.setScreen(new FusionScreen());
            }
        });
    }

    static void refresh() {
        if (fetching) return;
        fetching = true;
        status = "Refreshing prices...";
        lastFetch = System.currentTimeMillis();
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.hypixel.net/v2/skyblock/bazaar"))
                .timeout(Duration.ofSeconds(20)).header("User-Agent", "ShardFusionMod/1.0").build();
        HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
            if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
            prices = Calc.parseBazaar(response.body());
            lastFetch = System.currentTimeMillis();
            status = null;
            version++;
        }).whenComplete((ok, error) -> {
            if (error != null) status = "Price update failed: " + error.getMessage();
            fetching = false;
        });
    }
}
