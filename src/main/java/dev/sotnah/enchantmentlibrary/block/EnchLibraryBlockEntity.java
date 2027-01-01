package dev.sotnah.enchantmentlibrary.block;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import dev.sotnah.enchantmentlibrary.Config;
import dev.sotnah.enchantmentlibrary.LevelUnlock;
import dev.sotnah.enchantmentlibrary.LibraryConstants;
import dev.sotnah.enchantmentlibrary.ModRegistry;
import dev.sotnah.enchantmentlibrary.component.LibraryData;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public abstract class EnchLibraryBlockEntity extends BlockEntity {

    // ── Tier definitions (single source of truth) ───────────────────────────
    public enum Tier {
        TIER1(LibraryConstants.DEFAULT_TIER1_MAX_LEVEL),
        TIER2(LibraryConstants.DEFAULT_TIER2_MAX_LEVEL),
        TIER3(LibraryConstants.DEFAULT_TIER3_MAX_LEVEL);

        public final int defaultMaxLevel;

        Tier(int defaultMaxLevel) {
            this.defaultMaxLevel = defaultMaxLevel;
        }
    }

    protected final Object2LongMap<Holder<Enchantment>> points = new Object2LongOpenHashMap<>();
    protected final Object2IntMap<Holder<Enchantment>> maxLevels = new Object2IntOpenHashMap<>();
    protected final Set<EnchLibraryMenu> activeMenus = ConcurrentHashMap.newKeySet();
    private final Storage<ItemVariant> itemStorage = new BookStorage();

    private record StateSnapshot(Object2LongMap<Holder<Enchantment>> points,
            Object2IntMap<Holder<Enchantment>> maxLevels) {
    }

    protected final Tier tier;
    private int lastAppliedConfigEpoch = Integer.MIN_VALUE;

    protected EnchLibraryBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
            Tier tier) {
        super(type, pos, state);
        this.tier = tier;
    }

    // ── Core Mechanics ─────────────────────────────────────────────────────────

    /**
     * Deposits all enchantments from an enchanted book into this library, consuming
     * the book.
     */
    public void depositBook(ItemStack book) {
        if (!book.is(Items.ENCHANTED_BOOK))
            return;
        this.storeEnchantments(book, 1L);
        this.markUpdated();
    }

    /**
     * Deposits all enchantments from an item into this library.
     * <p>
     * The caller is responsible for consuming/clearing the item; this method only
     * updates the library's points and max-level tracking.
     */
    public void depositEnchantsFromItem(ItemStack stack) {
        if (stack.isEmpty() || EnchantmentHelper.getEnchantmentsForCrafting(stack).isEmpty())
            return;
        this.storeEnchantments(stack, stack.getCount());
        this.markUpdated();
    }

    /**
     * Adds the points of an item's enchantments without notifying anyone, so it can
     * run inside a transfer transaction that may still be rolled back.
     */
    private void storeEnchantments(ItemStack stack, long count) {
        this.ensureConfigApplied();
        ItemEnchantments enchantments = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            Holder<Enchantment> ench = entry.getKey();
            if (Config.isBlacklisted(ench)) {
                continue;
            }
            int enchLevel = entry.getIntValue();

            long newPoints = this.points.getLong(ench) + levelToPoints(enchLevel) * count;
            if (newPoints < 0L)
                newPoints = this.getMaxPoints(); // overflow guard
            this.points.put(ench, Math.min(this.getMaxPoints(), newPoints));

            int currentMax = this.maxLevels.getInt(ench);
            this.maxLevels.put(ench, Math.min(this.getMaxLevel(), Math.max(currentMax, enchLevel)));
        }
    }

    /**
     * Extracts an enchantment level onto an item (typically an enchanted book in
     * the output slot).
     *
     * @param ench        the enchantment to extract
     * @param stack       the target item stack
     * @param targetLevel the exact enchantment level to extract
     */
    public boolean extractEnchant(Holder<Enchantment> ench, ItemStack stack, int targetLevel) {
        this.ensureConfigApplied();
        int currentLevel = EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(ench);

        if (!canExtract(ench, targetLevel, currentLevel))
            return false;

        long cost = levelToPoints(targetLevel) - levelToPoints(currentLevel);

        // Final guard: verify points haven't changed since the canExtract() check to
        // prevent exploits
        long currentPoints = this.points.getLong(ench);
        if (currentPoints < cost) {
            return false;
        }

        this.points.put(ench, Math.max(0L, currentPoints - cost));

        EnchantmentHelper.updateEnchantments(stack, mut -> mut.set(ench, targetLevel));

        this.markUpdated();
        return true;
    }

    /**
     * @return true if the library has enough points and the target level is
     *         unlocked, see {@link #getUnlockedLevel}.
     */
    public boolean canExtract(Holder<Enchantment> ench, int targetLevel, int currentLevel) {
        this.ensureConfigApplied();
        if (Config.isBlacklisted(ench))
            return false;
        if (targetLevel <= currentLevel)
            return false;
        if (this.getUnlockedLevel(ench) < targetLevel)
            return false;
        long cost = levelToPoints(targetLevel) - levelToPoints(currentLevel);
        return this.points.getLong(ench) >= cost;
    }

    /**
     * Refunds an enchantment level (or points) from an item back into the library.
     */
    public void refundEnchant(Holder<Enchantment> ench, ItemStack stack, boolean all) {
        this.ensureConfigApplied();
        if (Config.isBlacklisted(ench)) {
            return;
        }
        ItemEnchantments enchantments = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        int currentLevel = enchantments.getLevel(ench);
        if (currentLevel <= 0)
            return;

        int nextLevel;
        if (all) {
            nextLevel = 0;
        } else {
            nextLevel = currentLevel - 1;
        }

        long refundAmount = levelToPoints(currentLevel) - levelToPoints(nextLevel);

        long newPoints = this.points.getLong(ench) + refundAmount;
        if (newPoints < 0L)
            newPoints = this.getMaxPoints(); // overflow guard
        this.points.put(ench, Math.min(this.getMaxPoints(), newPoints));

        // Update the book's enchantments
        EnchantmentHelper.updateEnchantments(stack, mut -> {
            if (nextLevel > 0) {
                mut.set(ench, nextLevel);
            } else {
                mut.removeIf(h -> h.equals(ench));
            }
        });

        this.markUpdated();
    }

    // Max level is capped at 50 in Config to prevent the "Bitshift Overflow" bug
    public static long levelToPoints(int level) {
        if (level <= 0) return 0L;
        // Java long shifts are masked to & 63, so level >= 64 wraps around and produces
        // incorrect small values. Any level this high would astronomically exceed any
        // sane maxPoints cap, so return Long.MAX_VALUE and let the caller clamp it.
        if (level >= 64) return Long.MAX_VALUE;
        return 1L << (level - 1);
    }

    // ── Data Component Conversion ──────────────────────────────────────────────

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(ModRegistry.LIBRARY_DATA, this.toLibraryData());
    }

    /**
     * Converts runtime holder-keyed maps to a serializable {@link LibraryData} for
     * item persistence.
     */
    public LibraryData toLibraryData() {
        Object2LongMap<Identifier> pts = new Object2LongOpenHashMap<>();
        for (Object2LongMap.Entry<Holder<Enchantment>> e : this.points.object2LongEntrySet()) {
            e.getKey().unwrapKey().ifPresent(key -> pts.put(key.identifier(), e.getLongValue()));
        }
        Object2IntMap<Identifier> lvls = new Object2IntOpenHashMap<>();
        for (Object2IntMap.Entry<Holder<Enchantment>> e : this.maxLevels.object2IntEntrySet()) {
            e.getKey().unwrapKey().ifPresent(key -> lvls.put(key.identifier(), e.getIntValue()));
        }
        return new LibraryData(pts, lvls);
    }

    /**
     * Loads a {@link LibraryData} component from an item into this block entity's
     * runtime maps.
     */
    public void loadLibraryData(LibraryData data, RegistryLookup<Enchantment> lookup) {
        this.points.clear();
        this.maxLevels.clear();
        data.points().forEach((loc, val) -> lookup.get(ResourceKey.create(Registries.ENCHANTMENT, loc))
                .ifPresent(holder -> this.points.put(holder, val)));
        data.maxLevels().forEach((loc, val) -> lookup.get(ResourceKey.create(Registries.ENCHANTMENT, loc))
                .ifPresent(holder -> this.maxLevels.put(holder, val)));
        this.ensureConfigApplied();
    }

    // ── BlockEntity NBT (world save/load) ──────────────────────────────────────

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        writeEnchData(output);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        readEnchData(input, input.lookup().lookupOrThrow(Registries.ENCHANTMENT));
        this.ensureConfigApplied();
    }

    @Override
    public net.minecraft.network.protocol.@Nullable Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveCustomOnly(registries);
    }

    private void writeEnchData(ValueOutput output) {
        output.store("library_data", LibraryData.CODEC, this.toLibraryData());
    }

    private void readEnchData(ValueInput input, RegistryLookup<Enchantment> lookup) {
        input.read("library_data", LibraryData.CODEC).ifPresent(data -> this.loadLibraryData(data, lookup));
    }

    private void ensureConfigApplied() {
        int epoch = Config.getTierConfigEpoch();
        if (this.lastAppliedConfigEpoch == epoch) {
            return;
        }
        this.lastAppliedConfigEpoch = epoch;
        boolean changed = this.applyConfigConstraints();
        if (changed && this.level != null && !this.level.isClientSide()) {
            this.markUpdated();
        }
    }

    private boolean applyConfigConstraints() {
        boolean changed = false;
        int tierMaxLevel = this.getMaxLevel();
        long tierMaxPoints = this.getMaxPoints();

        var pointsIt = this.points.object2LongEntrySet().iterator();
        while (pointsIt.hasNext()) {
            Object2LongMap.Entry<Holder<Enchantment>> entry = pointsIt.next();
            if (Config.isBlacklisted(entry.getKey())) {
                pointsIt.remove();
                changed = true;
                continue;
            }
            long clamped = Math.max(0L, Math.min(tierMaxPoints, entry.getLongValue()));
            if (clamped != entry.getLongValue()) {
                entry.setValue(clamped);
                changed = true;
            }
        }

        var levelIt = this.maxLevels.object2IntEntrySet().iterator();
        while (levelIt.hasNext()) {
            Object2IntMap.Entry<Holder<Enchantment>> entry = levelIt.next();
            if (Config.isBlacklisted(entry.getKey())) {
                levelIt.remove();
                changed = true;
                continue;
            }
            int clamped = Math.max(0, Math.min(tierMaxLevel, entry.getIntValue()));
            if (clamped != entry.getIntValue()) {
                entry.setValue(clamped);
                changed = true;
            }
        }
        return changed;
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private void syncToClient() {
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(),
                    Block.UPDATE_CLIENTS);
        }
    }

    private void notifyMenus() {
        // Prune stale menus (player disconnected, crashed, or moved away)
        this.activeMenus.removeIf(EnchLibraryMenu::isStale);
        for (EnchLibraryMenu menu : this.activeMenus) {
            menu.onChanged();
        }
    }

    /**
     * Marks the block entity as changed, syncs it to tracking clients, and notifies
     * active menus.
     * This ensures external observers of this block entity are updated.
     */
    protected void markUpdated() {
        this.setChanged();
        this.syncToClient();
        this.notifyMenus();
    }

    // ── Accessors ──────────────────────────────────────────────────────────────
    public Object2LongMap<Holder<Enchantment>> getPoints() {
        this.ensureConfigApplied();
        return Object2LongMaps.unmodifiable(this.points);
    }
    public Object2IntMap<Holder<Enchantment>> getMaxLevels() {
        this.ensureConfigApplied();
        return Object2IntMaps.unmodifiable(this.maxLevels);
    }

    /**
     * Highest level that stored points may buy, depending on the configured
     * {@link LevelUnlock}. The tier always caps it.
     */
    public int getUnlockedLevel(Holder<Enchantment> ench) {
        this.ensureConfigApplied();
        int deposited = this.maxLevels.getInt(ench);
        return switch (Config.levelUnlock()) {
            case HIGHEST_DEPOSITED -> deposited;
            case ENCHANTMENT_MAX -> Math.min(this.getMaxLevel(), Math.max(ench.value().getMaxLevel(), deposited));
            case TIER_MAX -> this.getMaxLevel();
        };
    }

    public int getMaxLevel() {
        return Config.getTierLimits(this.tier).maxLevel();
    }

    public long getMaxPoints() {
        return Config.getTierLimits(this.tier).maxPoints();
    }
    public Storage<ItemVariant> getItemStorage() {
        return this.itemStorage;
    }

    // ── Item storage (hopper and pipe support) ─────────────────────────────────

    /** Accepts enchanted books and never gives anything back. */
    private class BookStorage extends SnapshotParticipant<StateSnapshot> implements InsertionOnlyStorage<ItemVariant> {
        @Override
        public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            if (maxAmount < 1 || !resource.isOf(Items.ENCHANTED_BOOK)) {
                return 0;
            }
            this.updateSnapshots(transaction);
            EnchLibraryBlockEntity.this.storeEnchantments(resource.toStack(), 1L);
            return 1;
        }

        @Override
        protected StateSnapshot createSnapshot() {
            return new StateSnapshot(new Object2LongOpenHashMap<>(points), new Object2IntOpenHashMap<>(maxLevels));
        }

        @Override
        protected void readSnapshot(StateSnapshot snapshot) {
            points.clear();
            points.putAll(snapshot.points);
            maxLevels.clear();
            maxLevels.putAll(snapshot.maxLevels);
        }

        @Override
        protected void onFinalCommit() {
            EnchLibraryBlockEntity.this.markUpdated();
        }
    }

    public static class Tier1Tile extends EnchLibraryBlockEntity {
        public Tier1Tile(BlockPos pos, BlockState state) {
            super(ModRegistry.BLOCK_ENTITY_TIER1, pos, state, Tier.TIER1);
        }
    }

    public static class Tier2Tile extends EnchLibraryBlockEntity {
        public Tier2Tile(BlockPos pos, BlockState state) {
            super(ModRegistry.BLOCK_ENTITY_TIER2, pos, state, Tier.TIER2);
        }
    }

    public static class Tier3Tile extends EnchLibraryBlockEntity {
        public Tier3Tile(BlockPos pos, BlockState state) {
            super(ModRegistry.BLOCK_ENTITY_TIER3, pos, state, Tier.TIER3);
        }
    }
}
