package upgrader.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import upgrader.Net;

public class UpgraderClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Open.TYPE, (data, ctx) -> {
            if (ctx.client().screen instanceof UpgraderScreen screen) screen.update(data);
            else ctx.client().setScreen(new UpgraderScreen(data));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.Result.TYPE, (result, ctx) -> {
            if (ctx.client().screen instanceof UpgraderScreen screen) screen.spin(result);
        });
    }
}
