package me.beee.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.client.session.Session;
import net.minecraft.client.session.report.AbuseReportContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Everything in the client that is tied to the signed-in account. */
@Mixin(MinecraftClient.class)
public interface SessionAccessor {
    @Mutable @Accessor("session")
    void beee$setSession(Session value);

    @Accessor("userApiService")
    UserApiService beee$getUserApiService();

    @Mutable @Accessor("userApiService")
    void beee$setUserApiService(UserApiService value);

    @Accessor("userPropertiesFuture")
    CompletableFuture<UserApiService.UserProperties> beee$getUserPropertiesFuture();

    @Mutable @Accessor("userPropertiesFuture")
    void beee$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> value);

    @Accessor("gameProfileFuture")
    CompletableFuture<ProfileResult> beee$getGameProfileFuture();

    @Mutable @Accessor("gameProfileFuture")
    void beee$setGameProfileFuture(CompletableFuture<ProfileResult> value);

    @Accessor("socialInteractionsManager")
    SocialInteractionsManager beee$getSocialInteractionsManager();

    @Mutable @Accessor("socialInteractionsManager")
    void beee$setSocialInteractionsManager(SocialInteractionsManager value);

    @Accessor("profileKeys")
    ProfileKeys beee$getProfileKeys();

    @Mutable @Accessor("profileKeys")
    void beee$setProfileKeys(ProfileKeys value);

    @Accessor("abuseReportContext")
    AbuseReportContext beee$getAbuseReportContext();

    @Mutable @Accessor("abuseReportContext")
    void beee$setAbuseReportContext(AbuseReportContext value);
}
