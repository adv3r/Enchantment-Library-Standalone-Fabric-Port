package dev.sotnah.enchantmentlibrary.network;

import java.util.HashSet;
import java.util.Set;

import dev.sotnah.enchantmentlibrary.Config;
import dev.sotnah.enchantmentlibrary.EnchantmentLibraryMod;
import dev.sotnah.enchantmentlibrary.LevelUnlock;
import dev.sotnah.enchantmentlibrary.RequiredPickaxe;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent from server to client on join and after a config reload, so that the GUI
 * shows the limits and costs the server actually enforces.
 */
public record ConfigSyncPayload(Config.Values values) implements CustomPacketPayload {
    public static final Type<ConfigSyncPayload> TYPE = new Type<>(EnchantmentLibraryMod.id("config_sync"));

    private static final StreamCodec<FriendlyByteBuf, Config.TierLimitsRecord> TIER_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Config.TierLimitsRecord::maxLevel,
            ByteBufCodecs.VAR_LONG, Config.TierLimitsRecord::maxPoints,
            enumCodec(RequiredPickaxe.class), Config.TierLimitsRecord::requiredPickaxe,
            Config.TierLimitsRecord::new);

    private static final StreamCodec<FriendlyByteBuf, Set<Identifier>> BLACKLIST_CODEC = ByteBufCodecs
            .collection(HashSet::new, Identifier.STREAM_CODEC);

    public static final StreamCodec<FriendlyByteBuf, ConfigSyncPayload> STREAM_CODEC = StreamCodec.composite(
            TIER_CODEC, Config.Values::tier1,
            TIER_CODEC, Config.Values::tier2,
            TIER_CODEC, Config.Values::tier3,
            BLACKLIST_CODEC, Config.Values::blacklist,
            ByteBufCodecs.VAR_INT, Config.Values::baseXpMultiplier,
            ByteBufCodecs.BOOL, Config.Values::requireXpForExtraction,
            ByteBufCodecs.BOOL, Config.Values::enableDisenchantButton,
            enumCodec(LevelUnlock.class), Config.Values::levelUnlock,
            Config.Values::new).map(ConfigSyncPayload::new, ConfigSyncPayload::values);

    private static <E extends Enum<E>> StreamCodec<FriendlyByteBuf, E> enumCodec(Class<E> type) {
        return StreamCodec.of(FriendlyByteBuf::writeEnum, buf -> buf.readEnum(type));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
