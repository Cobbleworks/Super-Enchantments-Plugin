package org.example.listeners;

import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.example.SuperEnchantments;
import org.example.enchantments.CustomEnchantment;
import org.example.util.CustomEnchantmentManager;
import org.example.util.CustomEnchantmentManager.StoredEnchantment;

import java.util.Objects;
import java.util.Optional;

/**
 * Lets anvils apply custom enchantment books to items and merge them with other books.
 */
public class EnchantmentBookListener implements Listener {

    private static final int DEFAULT_COST_PER_LEVEL = 3;

    private final SuperEnchantments plugin;
    private final CustomEnchantmentManager manager;

    public EnchantmentBookListener(SuperEnchantments plugin) {
        this.plugin = plugin;
        this.manager = plugin.getCustomEnchantmentManager();
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        AnvilInventory anvil = event.getInventory();
        ItemStack target = anvil.getItem(0);
        ItemStack book = anvil.getItem(1);
        if (isEmpty(target) || isEmpty(book)) {
            return;
        }

        Optional<StoredEnchantment> stored = manager.getStoredEnchantment(book);
        if (!stored.isPresent()) {
            return;
        }

        CustomEnchantment enchantment = stored.get().getEnchantment();
        int level = resultingLevel(target, enchantment, stored.get().getLevel());
        if (level == 0) {
            // Without this, renaming the item would use up a book that has no effect on it.
            if (!hasVanillaEnchantments(book)) {
                event.setResult(null);
            }
            return;
        }

        // A book can also hold vanilla enchantments; keep what the server already worked out for them.
        ItemStack vanillaResult = event.getResult();
        boolean hasVanillaResult = !isEmpty(vanillaResult);
        ItemStack base = hasVanillaResult ? vanillaResult : renamed(target, anvil.getRenameText());

        ItemStack result = target.getType() == Material.ENCHANTED_BOOK
                ? manager.storeInBook(base, enchantment, level)
                : manager.applyCustomEnchantment(base, enchantment, level);
        int priorWork = Math.max(priorWork(target), priorWork(book));
        setPriorWork(result, priorWork * 2 + 1);
        event.setResult(result);

        int costPerLevel = Math.max(0, plugin.getConfig().getInt("books.anvil-cost-per-level", DEFAULT_COST_PER_LEVEL));
        int baseCost = hasVanillaResult ? Math.max(0, anvil.getRepairCost()) : priorWork(target) + priorWork(book);
        int cost = Math.max(1, baseCost + costPerLevel * level);
        anvil.setRepairCost(cost);
        // Newer servers keep the second item when they only see a rename, which would hand the book back.
        anvil.setRepairCostAmount(1);

        // The server resets the cost after this event when vanilla has no result of its own.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!Objects.equals(target, anvil.getItem(0)) || !Objects.equals(book, anvil.getItem(1))
                    || !Objects.equals(result, anvil.getItem(2))) {
                return;
            }
            anvil.setRepairCost(cost);
            anvil.setRepairCostAmount(1);
            for (HumanEntity viewer : event.getViewers()) {
                if (viewer instanceof Player) {
                    ((Player) viewer).updateInventory();
                }
            }
        });
    }

    /**
     * Follows the vanilla rule: equal levels add up to the next one, otherwise the higher level wins.
     *
     * @return the level the target ends up with, or 0 if the book changes nothing
     */
    private int resultingLevel(ItemStack target, CustomEnchantment enchantment, int bookLevel) {
        int current;
        if (target.getType() == Material.ENCHANTED_BOOK) {
            Optional<StoredEnchantment> existing = manager.getStoredEnchantment(target);
            if (existing.isPresent() && existing.get().getEnchantment() != enchantment) {
                return 0;
            }
            current = existing.map(StoredEnchantment::getLevel).orElse(0);
        } else {
            // An anvil uses up the whole stack, so one book must not enchant many items at once.
            if (target.getAmount() != 1 || !enchantment.canApplyTo(target)) {
                return 0;
            }
            current = manager.getCustomEnchantmentLevel(target, enchantment.getName());
        }

        int level = current == bookLevel
                ? Math.min(current + 1, enchantment.getMaxLevel())
                : Math.max(current, bookLevel);
        return level > current ? level : 0;
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private static boolean hasVanillaEnchantments(ItemStack book) {
        ItemMeta meta = book.getItemMeta();
        return meta instanceof EnchantmentStorageMeta && ((EnchantmentStorageMeta) meta).hasStoredEnchants();
    }

    private static ItemStack renamed(ItemStack item, String name) {
        ItemStack result = item.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta != null && name != null && !name.trim().isEmpty()
                && !(meta.hasDisplayName() && meta.getDisplayName().equals(name))) {
            meta.setDisplayName(name);
            result.setItemMeta(meta);
        }
        return result;
    }

    private static int priorWork(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta instanceof Repairable ? ((Repairable) meta).getRepairCost() : 0;
    }

    private static void setPriorWork(ItemStack item, int value) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Repairable) {
            ((Repairable) meta).setRepairCost(value);
            item.setItemMeta(meta);
        }
    }
}
