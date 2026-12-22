package org.example.util;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.example.SuperEnchantments;
import org.example.enchantments.CustomEnchantment;
import org.example.enchantments.custom.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Registers custom enchantment definitions and reads or writes their item state.
 */
public class CustomEnchantmentManager {

    private static final String BOOK_HINT = "Combine with an item in an anvil";

    private final SuperEnchantments plugin;
    private final Map<String, CustomEnchantment> customEnchantments;
    // Kept apart from the item keys so that holding a book never triggers its enchantment.
    private final NamespacedKey bookEnchantmentKey;
    private final NamespacedKey bookLevelKey;

    public CustomEnchantmentManager(SuperEnchantments plugin) {
        this.plugin = plugin;
        this.customEnchantments = new HashMap<>();
        this.bookEnchantmentKey = new NamespacedKey(plugin, "book_enchantment");
        this.bookLevelKey = new NamespacedKey(plugin, "book_level");
        initializeCustomEnchantments();
    }

    private void initializeCustomEnchantments() {
        registerEnchantment(new ArrowStormEnchantment(plugin));
        registerEnchantment(new BlazingShotEnchantment(plugin));
        registerEnchantment(new PoisonEnchantment(plugin));
        registerEnchantment(new LightningEnchantment(plugin));
        registerEnchantment(new FrostBiteEnchantment(plugin));
        registerEnchantment(new VoidStepEnchantment(plugin));
        registerEnchantment(new ExplosiveTipEnchantment(plugin));
        registerEnchantment(new SoulDrainEnchantment(plugin));
        registerEnchantment(new PackLeaderEnchantment(plugin));
    }

    private void registerEnchantment(CustomEnchantment enchantment) {
        customEnchantments.put(enchantment.getName().toLowerCase(), enchantment);
    }

    public Optional<CustomEnchantment> getCustomEnchantment(String name) {
        return Optional.ofNullable(customEnchantments.get(name.toLowerCase()));
    }

    public List<String> getAllCustomEnchantmentNames() {
        return new ArrayList<>(customEnchantments.keySet());
    }

    public List<String> getAvailableCustomEnchantments(ItemStack item) {
        List<String> available = new ArrayList<>();

        for (CustomEnchantment enchantment : customEnchantments.values()) {
            if (enchantment.canApplyTo(item)) {
                available.add(enchantment.getName().toLowerCase());
            }
        }

        return available;
    }

    public ItemStack applyCustomEnchantment(ItemStack item, CustomEnchantment enchantment, int level) {
        if (item == null || item.getType().isAir()) {
            return item;
        }

        ItemStack result = item.clone();
        ItemMeta meta = result.getItemMeta();

        if (meta == null) {
            return result;
        }

        removeAllCustomEnchantments(result);
        meta = result.getItemMeta();

        if (meta == null) {
            return result;
        }

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();
        dataContainer.set(
                plugin.getCustomEnchantmentKey(enchantment.getName()),
                PersistentDataType.INTEGER,
                level
        );

        List<String> lore = meta.getLore();
        if (lore == null) {
            lore = new ArrayList<>();
        }

        String enchantmentLine = ChatColor.GRAY + enchantment.getDisplayName() + " " + getRomanNumeral(level);
        lore.add(enchantmentLine);

        meta.setLore(lore);
        result.setItemMeta(meta);

        return result;
    }

    public ItemStack createBook(CustomEnchantment enchantment, int level) {
        return storeInBook(new ItemStack(Material.ENCHANTED_BOOK), enchantment, level);
    }

    /**
     * Returns a copy of the enchanted book that holds the given custom enchantment.
     */
    public ItemStack storeInBook(ItemStack book, CustomEnchantment enchantment, int level) {
        ItemStack result = book.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) {
            return result;
        }

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();
        dataContainer.set(bookEnchantmentKey, PersistentDataType.STRING, enchantment.getName());
        dataContainer.set(bookLevelKey, PersistentDataType.INTEGER, level);

        List<String> lore = withoutEnchantmentLines(meta.getLore());
        lore.add(ChatColor.GRAY + enchantment.getDisplayName() + " " + getRomanNumeral(level));
        lore.add(ChatColor.DARK_GRAY + BOOK_HINT);
        meta.setLore(lore);
        result.setItemMeta(meta);
        return result;
    }

    public Optional<StoredEnchantment> getStoredEnchantment(ItemStack book) {
        if (book == null || book.getType() != Material.ENCHANTED_BOOK) {
            return Optional.empty();
        }

        ItemMeta meta = book.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();
        String name = dataContainer.get(bookEnchantmentKey, PersistentDataType.STRING);
        Integer level = dataContainer.get(bookLevelKey, PersistentDataType.INTEGER);
        if (name == null || level == null || level < 1) {
            return Optional.empty();
        }
        return getCustomEnchantment(name).map(enchantment -> new StoredEnchantment(enchantment, level));
    }

    private void removeAllCustomEnchantments(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();

        for (String enchantmentName : customEnchantments.keySet()) {
            dataContainer.remove(plugin.getCustomEnchantmentKey(enchantmentName));
        }

        List<String> lore = meta.getLore();
        if (lore != null) {
            List<String> newLore = withoutEnchantmentLines(lore);
            meta.setLore(newLore.isEmpty() ? null : newLore);
        }

        item.setItemMeta(meta);
    }

    private List<String> withoutEnchantmentLines(List<String> lore) {
        List<String> remaining = new ArrayList<>();
        if (lore == null) {
            return remaining;
        }

        for (String line : lore) {
            String strippedLine = ChatColor.stripColor(line);
            boolean generated = strippedLine.equals(BOOK_HINT) || customEnchantments.values().stream()
                    .anyMatch(enchantment -> strippedLine.startsWith(enchantment.getDisplayName()));
            if (!generated) {
                remaining.add(line);
            }
        }
        return remaining;
    }

    public int getCustomEnchantmentLevel(ItemStack item, String enchantmentName) {
        if (item == null || item.getType().isAir()) {
            return 0;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return 0;
        }

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();
        Integer level = dataContainer.get(
                plugin.getCustomEnchantmentKey(enchantmentName),
                PersistentDataType.INTEGER
        );

        return level != null ? level : 0;
    }

    public boolean hasCustomEnchantment(ItemStack item, String enchantmentName) {
        return getCustomEnchantmentLevel(item, enchantmentName) > 0;
    }

    public Map<String, Integer> getAllCustomEnchantments(ItemStack item) {
        Map<String, Integer> enchantments = new HashMap<>();

        if (item == null || item.getType().isAir()) {
            return enchantments;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return enchantments;
        }

        PersistentDataContainer dataContainer = meta.getPersistentDataContainer();

        for (String enchantmentName : customEnchantments.keySet()) {
            Integer level = dataContainer.get(
                    plugin.getCustomEnchantmentKey(enchantmentName),
                    PersistentDataType.INTEGER
            );

            if (level != null && level > 0) {
                enchantments.put(enchantmentName, level);
            }
        }

        return enchantments;
    }

    private String getRomanNumeral(int number) {
        switch (number) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            default: return String.valueOf(number);
        }
    }

    /**
     * The custom enchantment and level held by an enchanted book.
     */
    public static final class StoredEnchantment {

        private final CustomEnchantment enchantment;
        private final int level;

        private StoredEnchantment(CustomEnchantment enchantment, int level) {
            this.enchantment = enchantment;
            this.level = level;
        }

        public CustomEnchantment getEnchantment() {
            return enchantment;
        }

        public int getLevel() {
            return level;
        }
    }
}
