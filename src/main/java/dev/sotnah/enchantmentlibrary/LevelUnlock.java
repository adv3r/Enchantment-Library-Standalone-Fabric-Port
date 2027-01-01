package dev.sotnah.enchantmentlibrary;

/** What limits the level that stored points can buy. The tier's max level always applies too. */
public enum LevelUnlock {
    /** Only levels up to the highest one ever deposited. */
    HIGHEST_DEPOSITED,
    /** The enchantment's normal maximum, or higher once such a book was deposited. */
    ENCHANTMENT_MAX,
    /** Everything up to the tier's max level. */
    TIER_MAX
}
