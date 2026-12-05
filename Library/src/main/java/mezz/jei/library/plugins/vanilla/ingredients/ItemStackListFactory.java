package mezz.jei.library.plugins.vanilla.ingredients;

import mezz.jei.api.constants.Tags;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IClientConfigs;
import mezz.jei.common.util.RegistryUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public final class ItemStackListFactory {
	private static final Logger LOGGER = LogManager.getLogger();
	private static final TagKey<CreativeModeTab> HIDDEN_FROM_RECIPE_VIEWERS = TagKey.create(
		Registries.CREATIVE_MODE_TAB,
		Tags.HIDDEN_FROM_RECIPE_VIEWERS
	);

	public static List<ItemStack> create() {
		IClientConfigs jeiClientConfigs = Internal.getClientConfigs();
		IClientConfig clientConfig = jeiClientConfigs.getClientConfig();
		final boolean showHidden = clientConfig.showHiddenIngredients().get();

		final List<ItemStack> itemList = new ArrayList<>();

		Minecraft minecraft = Minecraft.getInstance();
		FeatureFlagSet features = Optional.ofNullable(minecraft.player)
			.map(p -> p.connection)
			.map(ClientPacketListener::enabledFeatures)
			.orElse(FeatureFlagSet.of());

		final boolean hasOperatorItemsTabPermissions = showHidden ||
			minecraft.options.operatorItemsTab().get() ||
			Optional.of(minecraft)
				.map(m -> m.player)
				.map(Player::canUseGameMasterBlocks)
				.orElse(false);

		ClientLevel level = minecraft.level;
		if (level == null) {
			throw new NullPointerException("minecraft.level must be set before JEI fetches ingredients");
		}
		RegistryAccess registryAccess = level.registryAccess();
		final CreativeModeTab.ItemDisplayParameters displayParameters = new CreativeModeTab.ItemDisplayParameters(features, hasOperatorItemsTabPermissions, registryAccess);

		registryAccess
			.lookupOrThrow(Registries.CREATIVE_MODE_TAB)
			.listElements()
			.forEach(tabHolder -> {
				CreativeModeTab tab = tabHolder.value();
				if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
					LOGGER.debug(
						"Skipping creative tab: '{}' because it is type: {}",
						tab.getDisplayName().getString(),
						tab.getType()
					);
					return;
				}
				if (tabHolder.is(HIDDEN_FROM_RECIPE_VIEWERS)) {
					LOGGER.debug(
						"Skipping creative tab: '{}' because it has tag: '{}'",
						tab.getDisplayName().getString(),
						Tags.HIDDEN_FROM_RECIPE_VIEWERS
					);
					return;
				}
				try {
					tab.buildContents(displayParameters);
				} catch (RuntimeException | LinkageError e) {
					LOGGER.error(
						"Item Group crashed while building contents. Items from this group will be missing from the JEI ingredient list: {}",
						tab.getDisplayName().getString(),
						e
					);
					return;
				}

				@Unmodifiable
				Collection<ItemStack> displayItems;
				@Unmodifiable
				Collection<ItemStack> searchTabDisplayItems;
				try {
					displayItems = tab.getDisplayItems();
					searchTabDisplayItems = tab.getSearchTabDisplayItems();
				} catch (RuntimeException | LinkageError e) {
					LOGGER.error(
						"Item Group crashed while getting search tab display items. Some items from this group will be missing from the JEI ingredient list: {}",
						tab.getDisplayName().getString(),
						e
					);
					return;
				}

				if (displayItems.isEmpty() && searchTabDisplayItems.isEmpty()) {
					Level logLevel = Level.WARN;
					if (isKnownEmptyTab(tab)) {
						logLevel = Level.DEBUG;
					}
					LOGGER.log(logLevel,
						"Item Group has no display items and no search tab display items. Items from this group will be missing from the JEI ingredient list. {}",
						tab.getDisplayName().getString()
					);
					return;
				}

				addNonEmptyStacks(displayItems, itemList);
				if (!displayItems.equals(searchTabDisplayItems)) {
					addNonEmptyStacks(searchTabDisplayItems, itemList);
				}
			});

		if (showHidden) {
			// Append registry fallbacks so creative-tab stacks win when both have the same ingredient UID.
			addItemsFromRegistries(itemList, features);
		}

		replaceUncraftableFireworkStars(itemList);
		addFireworkRocketSamples(itemList);

		return itemList;
	}

	private static void replaceUncraftableFireworkStars(List<ItemStack> itemList) {
		for (int i = 0; i < itemList.size(); i++) {
			if (isUncraftableFireworkStar(itemList.get(i))) {
				// Remove every uncraftable candidate because several tabs can supply the same star.
				itemList.subList(i, itemList.size()).removeIf(ItemStackListFactory::isUncraftableFireworkStar);
				itemList.addAll(i, FireworkStarIngredientFactory.create());
				return;
			}
		}
	}

	private static boolean isUncraftableFireworkStar(ItemStack stack) {
		return stack.is(Items.FIREWORK_STAR) &&
			stack.getOrDefault(DataComponents.FIREWORK_EXPLOSION, FireworkExplosion.DEFAULT).colors().isEmpty();
	}

	private static void addFireworkRocketSamples(List<ItemStack> itemList) {
		for (int i = 0; i < itemList.size(); i++) {
			if (itemList.get(i).is(Items.FIREWORK_ROCKET)) {
				// Keep samples next to the existing rocket and respect tabs that omit it.
				itemList.addAll(i + 1, FireworkRocketIngredientFactory.create());
				return;
			}
		}
	}

	private static boolean isKnownEmptyTab(CreativeModeTab tab) {
		return tab.getDisplayName().getContents() instanceof TranslatableContents translatableContents &&
			translatableContents.getKey().equals("itemGroup.op");
	}

	private static void addNonEmptyStacks(Collection<ItemStack> stacks, List<ItemStack> itemList) {
		for (ItemStack itemStack : stacks) {
			if (!itemStack.isEmpty()) {
				itemList.add(itemStack);
			}
		}
	}

	private static void addItemsFromRegistries(List<ItemStack> itemList, FeatureFlagSet features) {
		LOGGER.debug("Collecting registry items and blocks because hidden ingredients are enabled");
		RegistryUtil.getRegistry(Registries.ITEM)
			.filterFeatures(features)
			.listElements()
			.map(ItemStack::new)
			.filter(stack -> !stack.isEmpty())
			.forEach(itemList::add);
		RegistryUtil.getRegistry(Registries.BLOCK)
			.filterFeatures(features)
			.listElements()
			.map(Holder.Reference::value)
			.map(ItemStack::new)
			.filter(stack -> !stack.isEmpty())
			.forEach(itemList::add);
	}
}
