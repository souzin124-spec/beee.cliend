package me.beee.account;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import me.beee.mixin.SessionAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.client.session.Session;
import net.minecraft.client.session.report.AbuseReportContext;
import net.minecraft.client.session.report.ReporterEnvironment;
import net.minecraft.util.Uuids;

/** Swaps the running session. Nothing is written to disk. */
final class AccountManager {
    private record Snapshot(Session session, UserApiService api,
            CompletableFuture<UserApiService.UserProperties> properties, CompletableFuture<ProfileResult> profile,
            SocialInteractionsManager social, ProfileKeys keys, AbuseReportContext reports) {
    }

    private static Snapshot original;

    private AccountManager() {
    }

    static void offline(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Session session = new Session(name, Uuids.getOfflinePlayerUuid(name), "0", Optional.empty(), Optional.empty());
        apply(mc, session, UserApiService.OFFLINE,
                CompletableFuture.completedFuture(UserApiService.OFFLINE_PROPERTIES), ProfileKeys.MISSING);
    }

    static void microsoft(String name, UUID uuid, String minecraftToken) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Session session = new Session(name, uuid, minecraftToken, Optional.empty(), Optional.empty());
        UserApiService api = new YggdrasilAuthenticationService(mc.getNetworkProxy())
                .createUserApiService(minecraftToken);
        CompletableFuture<UserApiService.UserProperties> properties = CompletableFuture.supplyAsync(() -> {
            try {
                return api.fetchProperties();
            } catch (Exception e) {
                return UserApiService.OFFLINE_PROPERTIES;
            }
        });
        apply(mc, session, api, properties, ProfileKeys.create(api, session, mc.runDirectory.toPath()));
    }

    private static void apply(MinecraftClient mc, Session session, UserApiService api,
            CompletableFuture<UserApiService.UserProperties> properties, ProfileKeys keys) {
        SessionAccessor a = (SessionAccessor) mc;
        if (original == null) {
            original = new Snapshot(mc.getSession(), a.beee$getUserApiService(), a.beee$getUserPropertiesFuture(),
                    a.beee$getGameProfileFuture(), a.beee$getSocialInteractionsManager(), a.beee$getProfileKeys(),
                    a.beee$getAbuseReportContext());
        }
        set(a, new Snapshot(session, api, properties, CompletableFuture.completedFuture(null),
                new SocialInteractionsManager(mc, api), keys,
                AbuseReportContext.create(ReporterEnvironment.ofIntegratedServer(), api)));
    }

    /** Goes back to the account the launcher started the game with. */
    static void restore() {
        if (original != null) set((SessionAccessor) MinecraftClient.getInstance(), original);
    }

    private static void set(SessionAccessor a, Snapshot s) {
        a.beee$setSession(s.session());
        a.beee$setUserApiService(s.api());
        a.beee$setUserPropertiesFuture(s.properties());
        a.beee$setGameProfileFuture(s.profile());
        a.beee$setSocialInteractionsManager(s.social());
        a.beee$setProfileKeys(s.keys());
        a.beee$setAbuseReportContext(s.reports());
    }
}
