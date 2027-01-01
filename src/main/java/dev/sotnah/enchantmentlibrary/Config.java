package dev.sotnah.enchantmentlibrary;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import dev.sotnah.enchantmentlibrary.block.EnchLibraryBlockEntity;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Mod configuration manager.
 * Manages snapshots via config events to prevent tight-coupling and performance
 * bottlenecks.
 */
@SuppressWarnings({ "deprecation" })
public class Config {

        public static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
        public static final ModConfigSpec SPEC;

        // --- Active Configurations ---
        public static final ModConfigSpec.IntValue tier1MaxLevel;
        public static final ModConfigSpec.IntValue tier2MaxLevel;
        public static final ModConfigSpec.IntValue tier3MaxLevel;

        public static final ModConfigSpec.LongValue tier1MaxPoints;
        public static final ModConfigSpec.LongValue tier2MaxPoints;
        public static final ModConfigSpec.LongValue tier3MaxPoints;

        public static final ModConfigSpec.EnumValue<RequiredPickaxe> tier1RequiredPickaxe;
        public static final ModConfigSpec.EnumValue<RequiredPickaxe> tier2RequiredPickaxe;
        public static final ModConfigSpec.EnumValue<RequiredPickaxe> tier3RequiredPickaxe;

        public static final ModConfigSpec.EnumValue<LevelUnlock> levelUnlock;

        public static final ModConfigSpec.BooleanValue keepInventory;
        public static final ModConfigSpec.BooleanValue requireSilkTouchForKeepInventory;

        public static final ModConfigSpec.ConfigValue<List<? extends String>> enchantmentBlacklist;

        public static final ModConfigSpec.BooleanValue enableDisenchantButton;

        public static final ModConfigSpec.IntValue baseXpMultiplier;
        public static final ModConfigSpec.BooleanValue requireXpForExtraction;

        // Optimization: Epoch increases only when inventory re-validation is strictly
        // required (tier levels/points or blacklist changes).
        private static final AtomicInteger TIER_CONFIG_EPOCH = new AtomicInteger(0);

        public record TierLimitsRecord(int maxLevel, long maxPoints, RequiredPickaxe requiredPickaxe) {
        }

        /**
         * Immutable snapshot of every setting the client needs to display correct
         * values. This is also what the server sends to joining players.
         */
        public record Values(TierLimitsRecord tier1, TierLimitsRecord tier2, TierLimitsRecord tier3,
                        Set<Identifier> blacklist, int baseXpMultiplier, boolean requireXpForExtraction,
                        boolean enableDisenchantButton, LevelUnlock levelUnlock) {

                TierLimitsRecord tier(EnchLibraryBlockEntity.Tier tier) {
                        return switch (tier) {
                                case TIER1 -> this.tier1;
                                case TIER2 -> this.tier2;
                                case TIER3 -> this.tier3;
                        };
                }

                boolean sameConstraints(Values other) {
                        return this.tier1.equals(other.tier1) && this.tier2.equals(other.tier2)
                                        && this.tier3.equals(other.tier3) && this.blacklist.equals(other.blacklist);
                }
        }

        /** Values from this installation's own config file. */
        private static volatile Values localValues = new Values(
                        new TierLimitsRecord(LibraryConstants.DEFAULT_TIER1_MAX_LEVEL,
                                        LibraryConstants.DEFAULT_TIER1_MAX_POINTS, RequiredPickaxe.IRON),
                        new TierLimitsRecord(LibraryConstants.DEFAULT_TIER2_MAX_LEVEL,
                                        LibraryConstants.DEFAULT_TIER2_MAX_POINTS, RequiredPickaxe.DIAMOND),
                        new TierLimitsRecord(LibraryConstants.DEFAULT_TIER3_MAX_LEVEL,
                                        LibraryConstants.DEFAULT_TIER3_MAX_POINTS, RequiredPickaxe.DIAMOND),
                        Set.of(), 40, true, true, LevelUnlock.ENCHANTMENT_MAX);

        /** Values of the remote server the client is connected to, if any. */
        private static volatile @Nullable Values remoteValues = null;

        // --- Initialization ---
        static {
                requireXpForExtraction = BUILDER
                                .comment("Whether XP is required to extract enchantments.")
                                .define("requireXpForExtraction", true);

                baseXpMultiplier = BUILDER
                                .comment("Base multiplier for XP extraction cost. Cost = baseXpMultiplier * (level * level).")
                                .defineInRange("baseXpMultiplier", 40, 0, 100000);

                enableDisenchantButton = BUILDER
                                .comment("Enables/disables disenchant button functionality.")
                                .define("enableDisenchantButton", true);

                keepInventory = BUILDER
                                .comment("If true, library keeps stored data when broken.")
                                .define("keepInventory", true);

                requireSilkTouchForKeepInventory = BUILDER
                                .comment(
                                                "If keepInventory is false and this is true, data is kept only when broken with a Silk Touch pickaxe.")
                                .define("requireSilkTouchForKeepInventory", false);

                enchantmentBlacklist = BUILDER
                                .comment(
                                                "Blacklist of enchantment ids (e.g. minecraft:sharpness). Blacklisted enchants are not storable/extractable. If an enchantment in the library is blacklisted, it will be deleted from the library.")
                                .defineList("enchantmentBlacklist", List.of(), Config::isValidIdentifierString);

                tier1MaxLevel = BUILDER.comment("Max enchantment level storable/extractable in tier 1 library.")
                                .defineInRange("tier1MaxLevel", LibraryConstants.DEFAULT_TIER1_MAX_LEVEL, 1, 50);
                tier2MaxLevel = BUILDER.comment("Max enchantment level storable/extractable in tier 2 library.")
                                .defineInRange("tier2MaxLevel", LibraryConstants.DEFAULT_TIER2_MAX_LEVEL, 1, 50);
                tier3MaxLevel = BUILDER.comment("Max enchantment level storable/extractable in tier 3 library.")
                                .defineInRange("tier3MaxLevel", LibraryConstants.DEFAULT_TIER3_MAX_LEVEL, 1, 50);

                long maxPointLimit = 10L * (1L << 49);

                tier1MaxPoints = BUILDER.comment("Max enchantment points storable per enchantment in tier 1 library.")
                                .defineInRange("tier1MaxPoints", LibraryConstants.DEFAULT_TIER1_MAX_POINTS, 1L,
                                                maxPointLimit);
                tier2MaxPoints = BUILDER.comment("Max enchantment points storable per enchantment in tier 2 library.")
                                .defineInRange("tier2MaxPoints", LibraryConstants.DEFAULT_TIER2_MAX_POINTS, 1L,
                                                maxPointLimit);
                tier3MaxPoints = BUILDER.comment("Max enchantment points storable per enchantment in tier 3 library.")
                                .defineInRange("tier3MaxPoints", LibraryConstants.DEFAULT_TIER3_MAX_POINTS, 1L,
                                                maxPointLimit);

                levelUnlock = BUILDER.comment("Which levels stored points can buy (never above the tier's max level).",
                                "HIGHEST_DEPOSITED: only up to the highest level ever deposited.",
                                "ENCHANTMENT_MAX: up to the enchantment's normal maximum, higher only after depositing such a book.",
                                "TIER_MAX: anything up to the tier's max level.")
                                .defineEnum("levelUnlock", LevelUnlock.ENCHANTMENT_MAX);

                String pickaxeComment = "Weakest pickaxe that makes the library drop. With a weaker one it is destroyed together with its contents. Tier ";
                tier1RequiredPickaxe = BUILDER.comment(pickaxeComment + "1.")
                                .defineEnum("tier1RequiredPickaxe", RequiredPickaxe.IRON);
                tier2RequiredPickaxe = BUILDER.comment(pickaxeComment + "2.")
                                .defineEnum("tier2RequiredPickaxe", RequiredPickaxe.DIAMOND);
                tier3RequiredPickaxe = BUILDER.comment(pickaxeComment + "3.")
                                .defineEnum("tier3RequiredPickaxe", RequiredPickaxe.DIAMOND);

                SPEC = BUILDER.build();
        }

        private static boolean isValidIdentifierString(Object value) {
                return value instanceof String str && Identifier.tryParse(str) != null;
        }

        // --- Snapshots ---

        /** Called when the config file is loaded or changed. */
        public static void onConfigChanged(ModConfig config) {
                if (config.getSpec() == SPEC) {
                        rebuildCaches();
                }
        }

        /**
         * Rebuilds the local snapshot from the config file.
         */
        public static void rebuildCaches() {
                Set<Identifier> blacklist = new HashSet<>();
                for (String raw : enchantmentBlacklist.get()) {
                        Identifier id = Identifier.tryParse(raw);
                        if (id != null) {
                                blacklist.add(id);
                        }
                }
                Values previous = current();
                localValues = new Values(
                                new TierLimitsRecord(tier1MaxLevel.get(), tier1MaxPoints.get(),
                                                tier1RequiredPickaxe.get()),
                                new TierLimitsRecord(tier2MaxLevel.get(), tier2MaxPoints.get(),
                                                tier2RequiredPickaxe.get()),
                                new TierLimitsRecord(tier3MaxLevel.get(), tier3MaxPoints.get(),
                                                tier3RequiredPickaxe.get()),
                                Set.copyOf(blacklist), baseXpMultiplier.get(), requireXpForExtraction.get(),
                                enableDisenchantButton.get(), levelUnlock.get());
                bumpEpochIfNeeded(previous);
        }

        /**
         * Client only: uses the given server's values until called with null on
         * disconnect.
         */
        public static void setRemoteValues(@Nullable Values values) {
                Values previous = current();
                remoteValues = values;
                bumpEpochIfNeeded(previous);
        }

        // The epoch only moves when stored data has to be re-validated.
        private static void bumpEpochIfNeeded(Values previous) {
                if (!previous.sameConstraints(current())) {
                        TIER_CONFIG_EPOCH.incrementAndGet();
                }
        }

        // --- Accessors ---

        private static Values current() {
                Values remote = remoteValues;
                return remote != null ? remote : localValues;
        }

        public static Values getLocalValues() {
                return localValues;
        }

        public static int getTierConfigEpoch() {
                return TIER_CONFIG_EPOCH.get();
        }

        public static TierLimitsRecord getTierLimits(EnchLibraryBlockEntity.Tier tier) {
                return current().tier(tier);
        }

        public static int baseXpMultiplier() {
                return current().baseXpMultiplier();
        }

        public static boolean requireXpForExtraction() {
                return current().requireXpForExtraction();
        }

        public static LevelUnlock levelUnlock() {
                return current().levelUnlock();
        }

        public static boolean enableDisenchantButton() {
                return current().enableDisenchantButton();
        }

        public static boolean isBlacklisted(Holder<Enchantment> enchantment) {
                return enchantment.unwrapKey().map(key -> current().blacklist().contains(key.identifier()))
                                .orElse(false);
        }
}
