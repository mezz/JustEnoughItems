package mezz.jei.test;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.common.chat.JeiChatItemLinks;
import mezz.jei.common.config.ClientConfigs;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.util.RegistryUtil;
import mezz.jei.common.util.StackHelper;
import mezz.jei.library.ingredients.IngredientManager;
import mezz.jei.library.ingredients.subtypes.SubtypeInterpreters;
import mezz.jei.library.ingredients.subtypes.SubtypeManager;
import mezz.jei.library.load.registration.IngredientManagerBuilder;
import mezz.jei.library.load.registration.SubtypeRegistration;
import mezz.jei.library.plugins.vanilla.VanillaPlugin;
import mezz.jei.library.plugins.vanilla.ingredients.ItemStackCodecs;
import mezz.jei.library.plugins.vanilla.ingredients.ItemStackHelper;
import mezz.jei.library.plugins.vanilla.ingredients.subtypes.ItemStackSubtypeInterpreter;
import mezz.jei.library.render.ItemStackRenderer;
import net.minecraft.DetectedVersion;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Fireworks;
import net.mezzdev.config.file.ConfigFileWatcherSettings;
import net.mezzdev.config.file.ConfigManager;
import net.mezzdev.config.schema.ConfigSchemaBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentAwareIngredientListTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.setVersion(DetectedVersion.BUILT_IN);
		Bootstrap.bootStrap();
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
			.forEach(DataComponentInitializers.PendingComponents::apply);
	}

	@BeforeEach
	void setRegistryAccess() {
		RegistryUtil.setRegistryAccess(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
	}

	@AfterEach
	void clearRegistryAccess() {
		RegistryUtil.setRegistryAccess(null);
	}

	@Test
	void namedVanillaRocketsHaveSeparateIngredientEntriesWithTheSameRecipeUid() {
		ItemStack first = new ItemStack(Items.FIREWORK_ROCKET);
		first.set(DataComponents.FIREWORKS, new Fireworks(1, List.of()));
		first.set(DataComponents.CUSTOM_NAME, Component.literal("Red rocket"));
		ItemStack second = first.copy();
		second.set(DataComponents.CUSTOM_NAME, Component.literal("Blue rocket"));
		Fixture fixture = fixture(List.of(first, second), vanillaSubtypes());

		assertEquals(2, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		fixture.manager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(second.copyWithCount(16)));

		var ingredients = fixture.manager.getAllTypedIngredients(VanillaTypes.ITEM_STACK).stream().toList();
		assertEquals(2, ingredients.size());
		assertNotEquals(fixture.helper.getUid(ingredients.getFirst(), UidContext.Ingredient),
			fixture.helper.getUid(ingredients.getLast(), UidContext.Ingredient));
		Object recipeUid = fixture.helper.getUid(first, UidContext.Recipe);
		assertTrue(ingredients.stream().allMatch(ingredient -> recipeUid.equals(fixture.helper.getUid(ingredient, UidContext.Recipe))));

		ItemStack longerFlight = first.copy();
		longerFlight.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
		assertNotEquals(recipeUid, fixture.helper.getUid(longerFlight, UidContext.Recipe));
		assertNotEquals(fixture.helper.getUid(first, UidContext.Ingredient), fixture.helper.getUid(longerFlight, UidContext.Ingredient));

		fixture.manager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(second.copyWithCount(8)));
		ItemStack remaining = fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).stream().findFirst().orElseThrow();
		assertEquals(1, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		assertTrue(ItemStack.isSameItemSameComponents(first, remaining));
	}

	@Test
	void componentDefaultsAndPatchesGiveTheSameIdentity() {
		ItemStack named = new ItemStack(Items.APPLE);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Custom apple"));
		ItemStack holderDefault = new ItemStack(Holder.direct(Items.APPLE,
			DataComponentMap.builder().addAll(named.getComponents()).build()));
		Fixture fixture = fixture(List.of(named, holderDefault), vanillaSubtypes());

		var registered = List.copyOf(fixture.manager.getAllTypedIngredients(VanillaTypes.ITEM_STACK));
		assertEquals(1, registered.size());
		assertTrue(fixture.stackHelper.isEquivalent(named, holderDefault, UidContext.Ingredient));
		assertEquals(Items.APPLE, fixture.helper.getUid(registered.getFirst(), UidContext.Recipe));
	}

	@Test
	void wearAndRepairCostDoNotSplitIngredientEntries() {
		ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
		ItemStack worn = pickaxe.copy();
		worn.setDamageValue(25);
		worn.set(DataComponents.REPAIR_COST, 3);
		Fixture fixture = fixture(List.of(pickaxe, worn), vanillaSubtypes());

		assertEquals(1, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		assertEquals(fixture.helper.getUid(pickaxe, UidContext.Ingredient), fixture.helper.getUid(worn, UidContext.Ingredient));
		assertTrue(ItemStack.isSameItemSameComponents(pickaxe, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).iterator().next()));

		fixture.manager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(worn));
		assertTrue(ItemStack.isSameItemSameComponents(worn, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).iterator().next()));
	}

	@Test
	void clientConfigControlsIngredientComponentExclusions(@TempDir Path tempDir) throws IOException {
		Path configFile = tempDir.resolve("jei-client.ini");
		ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
		worn.setDamageValue(25);
		worn.set(DataComponents.REPAIR_COST, 3);
		ItemStack named = new ItemStack(Items.IRON_PICKAXE);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Custom pickaxe"));

		IClientConfig defaults = loadClientConfig(configFile);
		var fallbackInterpreter = ItemStackSubtypeInterpreter.fromIgnoredComponentIds(defaults.ignoredIngredientComponents().get());
		assertNull(fallbackInterpreter.getSubtypeData(worn, UidContext.Ingredient));
		assertNotNull(fallbackInterpreter.getSubtypeData(named, UidContext.Ingredient));

		Files.writeString(configFile, """
			[ingredientList]
			ignoredIngredientComponents = ["minecraft:custom_name", "test:missing_component", "invalid ID"]
			""");
		IClientConfig customized = loadClientConfig(configFile);
		var configuredInterpreter = ItemStackSubtypeInterpreter.fromIgnoredComponentIds(customized.ignoredIngredientComponents().get());
		assertNotNull(configuredInterpreter.getSubtypeData(worn, UidContext.Ingredient));
		assertNull(configuredInterpreter.getSubtypeData(named, UidContext.Ingredient));
	}

	@Test
	void potionSubtypeDependsOnThePotionTypeInBothContexts() {
		ItemStack first = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
		first.set(DataComponents.CUSTOM_NAME, Component.literal("First aid"));
		ItemStack second = first.copy();
		second.set(DataComponents.CUSTOM_NAME, Component.literal("Travel supplies"));
		ItemStack differentPotion = PotionContents.createItemStack(Items.POTION, Potions.STRENGTH);
		Fixture fixture = fixture(List.of(first, second, differentPotion), vanillaSubtypes());

		assertEquals(2, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		for (UidContext context : UidContext.values()) {
			Object uid = fixture.helper.getUid(first, context);
			assertEquals(uid, fixture.helper.getUid(second, context));
			assertNotEquals(uid, fixture.helper.getUid(differentPotion, context));
		}
	}

	@Test
	void wearBandInterpreterTakesPrecedenceOverTheFallback() {
		SubtypeInterpreters interpreters = vanillaSubtypes();
		SubtypeRegistration registration = pluginRegistration(interpreters, "wear");
		registration.registerSubtypeInterpreter(Items.IRON_PICKAXE, (stack, context) -> {
			if (context != UidContext.Ingredient || !stack.isDamaged()) {
				return null;
			}
			return stack.getDamageValue() / 10;
		});
		ItemStack pristine = new ItemStack(Items.IRON_PICKAXE);
		pristine.set(DataComponents.CUSTOM_NAME, Component.literal("Miner"));
		ItemStack worn = pristine.copy();
		worn.setDamageValue(21);
		ItemStack sameBand = pristine.copy();
		sameBand.setDamageValue(29);
		ItemStack differentBand = pristine.copy();
		differentBand.setDamageValue(31);
		ItemStack differentName = worn.copy();
		differentName.set(DataComponents.CUSTOM_NAME, Component.literal("Builder"));
		Fixture fixture = fixture(List.of(pristine, worn, sameBand, differentBand, differentName), interpreters);

		assertEquals(3, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		Object wornUid = fixture.helper.getUid(worn, UidContext.Ingredient);
		assertEquals(wornUid, fixture.helper.getUid(sameBand, UidContext.Ingredient));
		assertNotEquals(wornUid, fixture.helper.getUid(differentBand, UidContext.Ingredient));
		assertEquals(wornUid, fixture.helper.getUid(differentName, UidContext.Ingredient));
		assertEquals(fixture.helper.getUid(pristine, UidContext.Recipe), fixture.helper.getUid(worn, UidContext.Recipe));
		assertEquals(Items.IRON_PICKAXE, fixture.helper.getUid(pristine, UidContext.Ingredient));
		Fixture withoutContribution = fixture(List.of(pristine, differentName), vanillaSubtypes());
		assertEquals(2, withoutContribution.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
	}

	@Test
	void recipeOnlyInterpreterSkipsTheFallbackInBothContexts() {
		SubtypeInterpreters interpreters = vanillaSubtypes();
		SubtypeRegistration registration = pluginRegistration(interpreters, "custom_name");
		registration.registerSubtypeInterpreter(Items.APPLE, (stack, context) -> switch (context) {
			case Recipe -> stack.get(DataComponents.CUSTOM_NAME);
			case Ingredient -> null;
		});
		ItemStack plain = new ItemStack(Items.APPLE);
		ItemStack named = plain.copy();
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Custom apple"));
		Fixture fixture = fixture(List.of(plain, named), interpreters);

		assertEquals(1, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		assertEquals(Items.APPLE, fixture.helper.getUid(named, UidContext.Ingredient));
		assertEquals(Items.APPLE, fixture.helper.getUid(plain, UidContext.Recipe));
		assertNotEquals(fixture.helper.getUid(plain, UidContext.Recipe), fixture.helper.getUid(named, UidContext.Recipe));
	}

	@Test
	void onePluginCanContributeIndependentSubtypeDataForTheSameItem() {
		SubtypeInterpreters interpreters = vanillaSubtypes();
		SubtypeRegistration registration = pluginRegistration(interpreters, "tools");
		registration.registerFromDataComponentTypes(Items.IRON_PICKAXE, DataComponents.DAMAGE);
		registration.registerFromDataComponentTypes(Items.IRON_PICKAXE, DataComponents.REPAIR_COST);

		Fixture fixture = fixture(pickaxeSubtypeVariants(), interpreters);

		assertEquals(3, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
	}

	@Test
	void pluginsContributeIndependentSubtypeDataInEitherRegistrationOrder() {
		List<Consumer<SubtypeInterpreters>> plugins = List.of(
			interpreters -> pluginRegistration(interpreters, "wear").registerSubtypeInterpreter(
				VanillaTypes.ITEM_STACK, Items.IRON_PICKAXE, (stack, context) -> switch (context) {
					case Ingredient -> stack.get(DataComponents.DAMAGE);
					case Recipe -> null;
				}
			),
			interpreters -> pluginRegistration(interpreters, "repairs").registerSubtypeInterpreter(
				Items.IRON_PICKAXE, (stack, context) -> switch (context) {
					case Ingredient -> stack.get(DataComponents.REPAIR_COST);
					case Recipe -> null;
				}
			)
		);
		List<ItemStack> items = pickaxeSubtypeVariants();
		Fixture forward = fixtureWithSubtypes(items, plugins);
		Fixture reverse = fixtureWithSubtypes(items, plugins.reversed());

		assertEquals(3, forward.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		assertEquals(3, reverse.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		for (ItemStack item : items) {
			Object forwardUid = forward.helper.getUid(item, UidContext.Ingredient);
			Object reverseUid = reverse.helper.getUid(item, UidContext.Ingredient);
			assertEquals(forwardUid, reverseUid);
			assertEquals(forwardUid.hashCode(), reverseUid.hashCode());
		}
	}

	@Test
	void shieldsRetainTheirColorVariantsWithAnAbsentSubtypeComponent() {
		ItemStack first = new ItemStack(Items.SHIELD);
		first.set(DataComponents.BASE_COLOR, DyeColor.RED);
		first.remove(DataComponents.BANNER_PATTERNS);
		ItemStack named = first.copy();
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Red shield"));
		ItemStack differentColor = first.copy();
		differentColor.set(DataComponents.BASE_COLOR, DyeColor.BLUE);
		Fixture fixture = fixture(List.of(first, named, differentColor), vanillaSubtypes());

		assertEquals(2, fixture.manager.getAllIngredients(VanillaTypes.ITEM_STACK).size());
		for (UidContext context : UidContext.values()) {
			Object uid = fixture.helper.getUid(first, context);
			assertEquals(uid, fixture.helper.getUid(named, context));
			assertNotEquals(uid, fixture.helper.getUid(differentColor, context));
		}
	}

	@Test
	void failedIngredientRegistrationDiscardsItsFallback() {
		SubtypeManager subtypes = new SubtypeManager(vanillaSubtypes());
		StackHelper stackHelper = new StackHelper(subtypes);
		ItemStackHelper helper = new ItemStackHelper(stackHelper, DummyColorHelper.INSTANCE);
		ItemStackHelper failingHelper = new ItemStackHelper(stackHelper, DummyColorHelper.INSTANCE) {
			@Override
			public boolean isIngredientOnServer(ItemStack ingredient) {
				throw new IllegalStateException("Ingredient validation failed");
			}
		};
		IngredientManagerBuilder builder = new IngredientManagerBuilder(subtypes, DummyColorHelper.INSTANCE, ContextMap.EMPTY);
		ItemStackRenderer renderer = new ItemStackRenderer();
		var codec = ItemStackCodecs.createStrictSingleItemCodec();
		ItemStack named = new ItemStack(Items.APPLE);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Custom apple"));

		assertThrows(IllegalStateException.class, () -> builder.register(
			VanillaTypes.ITEM_STACK,
			List.of(named),
			failingHelper,
			renderer,
			codec,
			testFallbackInterpreter()
		));
		assertEquals(Items.APPLE, helper.getUid(named, UidContext.Ingredient));

		builder.register(
			VanillaTypes.ITEM_STACK,
			List.of(new ItemStack(Items.APPLE), named),
			helper,
			renderer,
			codec,
			testFallbackInterpreter()
		);
		assertEquals(2, builder.build().getAllIngredients(VanillaTypes.ITEM_STACK).size());
	}

	@Test
	void plainItemLinksFitChatInputAndResolveAfterFraming() {
		ItemStack diamond = new ItemStack(Items.DIAMOND);
		Fixture fixture = fixture(List.of(diamond), vanillaSubtypes());
		var ingredient = fixture.manager.createTypedIngredient(VanillaTypes.ITEM_STACK, diamond, false).orElseThrow();
		String marker = JeiChatItemLinks.createLinkMarker(ingredient, fixture.manager);
		assertTrue(marker.length() <= 256, () -> "Marker exceeds the chat input limit: " + marker.length());
		var parsed = JeiChatItemLinks.parse(marker, link -> Optional.of("Diamond")).getSiblings().getFirst();
		var command = assertInstanceOf(ClickEvent.RunCommand.class, parsed.getStyle().getClickEvent());
		var link = JeiChatItemLinks.parseShowRecipeCommand(command.command()).orElseThrow();
		var resolved = JeiChatItemLinks.resolveTypedIngredient(link, fixture.manager).orElseThrow().getItemStack().orElseThrow();
		assertTrue(ItemStack.isSameItemSameComponents(diamond, resolved));
	}

	@Test
	void legacyPlainItemLinksResolveToRegisteredItems() {
		ItemStack diamond = new ItemStack(Items.DIAMOND);
		Fixture fixture = fixture(List.of(diamond), vanillaSubtypes());
		var link = JeiChatItemLinks.parseCommandArgument("v1:item_stack;minecraft:diamond").orElseThrow();
		var resolved = JeiChatItemLinks.resolveTypedIngredient(link, fixture.manager).orElseThrow().getItemStack().orElseThrow();
		assertTrue(ItemStack.isSameItemSameComponents(diamond, resolved));
	}

	@ParameterizedTest
	@MethodSource("chatSubtypeKeys")
	void chatLinksPreserveArbitrarySubtypeKeys(Object subtypeKey) {
		SubtypeInterpreters interpreters = vanillaSubtypes();
		SubtypeRegistration registration = pluginRegistration(interpreters, "chat_links");
		registration.registerSubtypeInterpreter(Items.APPLE, (stack, context) -> subtypeKey);
		ItemStack sample = custom("chat]link%5D");
		sample.set(DataComponents.CUSTOM_NAME, Component.literal("Blueberry [Linked] %5D"));
		Fixture fixture = fixture(List.of(sample), interpreters);
		var ingredient = fixture.manager.createTypedIngredient(VanillaTypes.ITEM_STACK, sample, false).orElseThrow();

		String marker = JeiChatItemLinks.createLinkMarker(ingredient, fixture.manager);
		var parsed = JeiChatItemLinks.parse(marker, link -> Optional.of(sample.getHoverName().getString())).getSiblings().getFirst();
		assertEquals("[" + sample.getHoverName().getString() + "]", parsed.getString());
		var command = assertInstanceOf(ClickEvent.RunCommand.class, parsed.getStyle().getClickEvent());
		var link = JeiChatItemLinks.parseShowRecipeCommand(command.command()).orElseThrow();
		var resolved = JeiChatItemLinks.resolveTypedIngredient(link, fixture.manager).orElseThrow().getItemStack().orElseThrow();
		assertTrue(ItemStack.isSameItemSameComponents(sample, resolved));
	}

	private static Stream<Object> chatSubtypeKeys() {
		ItemStack sample = custom("chat]link%5D");
		return Stream.of(
			"text] with literal %5D + and 雪",
			List.of("nested]", "literal%5D", List.of("+", "雪")),
			sample.getComponents(),
			sample.getComponentsPatch()
		);
	}

	private static SubtypeInterpreters vanillaSubtypes() {
		SubtypeInterpreters interpreters = new SubtypeInterpreters();
		VanillaPlugin vanillaPlugin = new VanillaPlugin();
		vanillaPlugin.registerItemSubtypes(new SubtypeRegistration(interpreters, vanillaPlugin.getPluginUid()));
		return interpreters;
	}

	private static SubtypeRegistration pluginRegistration(SubtypeInterpreters interpreters, String pluginName) {
		return new SubtypeRegistration(interpreters, Identifier.fromNamespaceAndPath("test", pluginName));
	}

	private static IClientConfig loadClientConfig(Path configFile) {
		var disabledWatcher = ConfigFileWatcherSettings.clientDefaults().withEnabled(false);
		var manager = new ConfigManager("JEI Component Exclusions Test", disabledWatcher, disabledWatcher);
		var builder = new ConfigSchemaBuilder("jei", configFile, "jei.config.client", manager);
		return new ClientConfigs(builder, false, manager.createInMemorySortingConfig(Comparator.naturalOrder(), true)).getClientConfig();
	}

	private static ItemStackSubtypeInterpreter testFallbackInterpreter() {
		return new ItemStackSubtypeInterpreter(List.of(DataComponents.DAMAGE, DataComponents.REPAIR_COST));
	}

	private static List<ItemStack> pickaxeSubtypeVariants() {
		ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
		worn.setDamageValue(1);
		worn.remove(DataComponents.REPAIR_COST);
		ItemStack repaired = worn.copy();
		repaired.remove(DataComponents.DAMAGE);
		repaired.set(DataComponents.REPAIR_COST, 1);
		ItemStack both = worn.copy();
		both.set(DataComponents.REPAIR_COST, 1);
		ItemStack named = both.copy();
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Named pickaxe"));
		// Both contributors can return 1, so their values must occupy distinct positions in the key.
		return List.of(worn, repaired, both, named);
	}

	private static Fixture fixtureWithSubtypes(List<ItemStack> items, List<Consumer<SubtypeInterpreters>> plugins) {
		SubtypeInterpreters interpreters = vanillaSubtypes();
		plugins.forEach(plugin -> plugin.accept(interpreters));
		return fixture(items, interpreters);
	}

	private static Fixture fixture(List<ItemStack> items, SubtypeInterpreters interpreters) {
		SubtypeManager subtypes = new SubtypeManager(interpreters);
		StackHelper stackHelper = new StackHelper(subtypes);
		ItemStackHelper helper = new ItemStackHelper(stackHelper, DummyColorHelper.INSTANCE);
		IngredientManagerBuilder builder = new IngredientManagerBuilder(subtypes, DummyColorHelper.INSTANCE, ContextMap.EMPTY);
		builder.register(
			VanillaTypes.ITEM_STACK,
			items,
			helper,
			new ItemStackRenderer(),
			ItemStackCodecs.createStrictSingleItemCodec(),
			testFallbackInterpreter()
		);
		return new Fixture(builder.build(), helper, stackHelper);
	}

	private static ItemStack stack(Item item) {
		// Use direct holders because unit tests do not bind the game's default item components.
		return new ItemStack(Holder.direct(item, DataComponents.COMMON_ITEM_COMPONENTS));
	}

	private static ItemStack custom(String variant) {
		ItemStack stack = stack(Items.APPLE);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("Blueberry"));
		CompoundTag data = new CompoundTag();
		data.putString("variant", variant);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
		return stack;
	}

	private record Fixture(IngredientManager manager, ItemStackHelper helper, StackHelper stackHelper) {
	}
}
