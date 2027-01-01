package mezz.jei.common.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Lifecycle;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProvider;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Serialized snapshot of server-side cooking fuel provider registries and the predicates they reference.
 */
public record CookingFuelRegistryData(
	PackedRegistry predicates,
	PackedRegistry intProviders,
	PackedRegistry floatProviders
) {
	private static final Logger LOGGER = LogManager.getLogger();
	private static final Set<ResourceKey<? extends Registry<?>>> FUEL_REGISTRY_KEYS = Set.of(
		Registries.PREDICATE,
		Registries.CONTEXT_INT_PROVIDER,
		Registries.CONTEXT_FLOAT_PROVIDER
	);

	public static final CookingFuelRegistryData EMPTY = new CookingFuelRegistryData(
		PackedRegistry.EMPTY,
		PackedRegistry.EMPTY,
		PackedRegistry.EMPTY
	);

	public static final StreamCodec<ByteBuf, CookingFuelRegistryData> STREAM_CODEC = StreamCodec.composite(
		PackedRegistry.STREAM_CODEC,
		CookingFuelRegistryData::predicates,
		PackedRegistry.STREAM_CODEC,
		CookingFuelRegistryData::intProviders,
		PackedRegistry.STREAM_CODEC,
		CookingFuelRegistryData::floatProviders,
		CookingFuelRegistryData::new
	);

	public record PackedRegistry(
		Map<Identifier, Tag> entries,
		Map<Identifier, List<Identifier>> tags
	) {
		public static final PackedRegistry EMPTY = new PackedRegistry(Map.of(), Map.of());

		public static final StreamCodec<ByteBuf, PackedRegistry> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.map(LinkedHashMap::new, Identifier.STREAM_CODEC, ByteBufCodecs.TAG),
			PackedRegistry::entries,
			ByteBufCodecs.map(LinkedHashMap::new, Identifier.STREAM_CODEC, Identifier.STREAM_CODEC.apply(ByteBufCodecs.list())),
			PackedRegistry::tags,
			PackedRegistry::new
		);
	}

	/**
	 * Captures all context int and float providers from the server's reloadable registries,
	 * along with any predicates they reference directly or transitively.
	 */
	public static CookingFuelRegistryData fromServer(HolderLookup.Provider serverRegistries) {
		RegistryOps<Tag> encodeOps = serverRegistries.createSerializationContext(NbtOps.INSTANCE);
		PackedRegistry intProviders = packRegistry(
			serverRegistries,
			Registries.CONTEXT_INT_PROVIDER,
			ContextIntProviders.DIRECT_CODEC,
			encodeOps
		);
		PackedRegistry floatProviders = packRegistry(
			serverRegistries,
			Registries.CONTEXT_FLOAT_PROVIDER,
			ContextFloatProviders.DIRECT_CODEC,
			encodeOps
		);
		PackedRegistry predicates = packReferencedPredicates(
			serverRegistries,
			intProviders,
			floatProviders,
			encodeOps
		);
		return new CookingFuelRegistryData(predicates, intProviders, floatProviders);
	}

	/**
	 * Decodes the synced registries on top of the client connection's registries.
	 * Entries that reference server-only registries absent on the client are skipped.
	 */
	public HolderLookup.Provider applyTo(HolderLookup.Provider connectionRegistries) {
		Map<ResourceKey<LootItemCondition>, Tag> remainingPredicates = toResourceKeyMap(Registries.PREDICATE, predicates.entries());
		Map<ResourceKey<ContextIntProvider>, Tag> remainingInts = toResourceKeyMap(Registries.CONTEXT_INT_PROVIDER, intProviders.entries());
		Map<ResourceKey<ContextFloatProvider>, Tag> remainingFloats = toResourceKeyMap(Registries.CONTEXT_FLOAT_PROVIDER, floatProviders.entries());

		Set<TagKey<LootItemCondition>> allowedPredicateTags = toTagKeySet(Registries.PREDICATE, predicates.tags().keySet());
		Set<TagKey<ContextIntProvider>> allowedIntTags = toTagKeySet(Registries.CONTEXT_INT_PROVIDER, intProviders.tags().keySet());
		Set<TagKey<ContextFloatProvider>> allowedFloatTags = toTagKeySet(Registries.CONTEXT_FLOAT_PROVIDER, floatProviders.tags().keySet());

		Set<ResourceKey<?>> loggedFailures = new LinkedHashSet<>();

		while (true) {
			MappedRegistry<LootItemCondition> predicateRegistry = new MappedRegistry<>(Registries.PREDICATE, Lifecycle.stable());
			MappedRegistry<ContextIntProvider> intRegistry = new MappedRegistry<>(Registries.CONTEXT_INT_PROVIDER, Lifecycle.stable());
			MappedRegistry<ContextFloatProvider> floatRegistry = new MappedRegistry<>(Registries.CONTEXT_FLOAT_PROVIDER, Lifecycle.stable());

			HolderGetter<LootItemCondition> predicateGetter = createRestrictedGetter(
				predicateRegistry.createRegistrationLookup(),
				remainingPredicates.keySet(),
				allowedPredicateTags
			);
			HolderGetter<ContextIntProvider> intGetter = createRestrictedGetter(
				intRegistry.createRegistrationLookup(),
				remainingInts.keySet(),
				allowedIntTags
			);
			HolderGetter<ContextFloatProvider> floatGetter = createRestrictedGetter(
				floatRegistry.createRegistrationLookup(),
				remainingFloats.keySet(),
				allowedFloatTags
			);

			HolderGetter.Provider decodeProvider = new HolderGetter.Provider() {
				@Override
				@SuppressWarnings("unchecked")
				public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> registryKey) {
					if (registryKey.equals(Registries.PREDICATE)) {
						return Optional.of((HolderGetter<T>) predicateGetter);
					}
					if (registryKey.equals(Registries.CONTEXT_INT_PROVIDER)) {
						return Optional.of((HolderGetter<T>) intGetter);
					}
					if (registryKey.equals(Registries.CONTEXT_FLOAT_PROVIDER)) {
						return Optional.of((HolderGetter<T>) floatGetter);
					}
					return connectionRegistries.lookup(registryKey);
				}
			};
			RegistryOps<Tag> decodeOps = decodeProvider.createSerializationContext(NbtOps.INSTANCE);

			DecodePassResult<LootItemCondition> predicateResult = decodeEntries(
				remainingPredicates,
				LootItemCondition.DIRECT_CODEC,
				decodeOps,
				loggedFailures
			);
			DecodePassResult<ContextIntProvider> intResult = decodeEntries(
				remainingInts,
				ContextIntProviders.DIRECT_CODEC,
				decodeOps,
				loggedFailures
			);
			DecodePassResult<ContextFloatProvider> floatResult = decodeEntries(
				remainingFloats,
				ContextFloatProviders.DIRECT_CODEC,
				decodeOps,
				loggedFailures
			);

			if (predicateResult.failed().isEmpty() && intResult.failed().isEmpty() && floatResult.failed().isEmpty()) {
				finalizeRegistry(predicateRegistry, predicateResult.decoded(), predicates.tags());
				finalizeRegistry(intRegistry, intResult.decoded(), intProviders.tags());
				finalizeRegistry(floatRegistry, floatResult.decoded(), floatProviders.tags());

				return HolderLookup.Provider.create(Stream.concat(
					connectionRegistries.listRegistries()
						.filter(lookup -> !FUEL_REGISTRY_KEYS.contains(lookup.key())),
					Stream.of(predicateRegistry, intRegistry, floatRegistry)
				));
			}

			remainingPredicates.keySet().removeAll(predicateResult.failed());
			remainingInts.keySet().removeAll(intResult.failed());
			remainingFloats.keySet().removeAll(floatResult.failed());
		}
	}

	private static <T> PackedRegistry packRegistry(
		HolderLookup.Provider serverRegistries,
		ResourceKey<? extends Registry<T>> registryKey,
		Codec<T> codec,
		RegistryOps<Tag> encodeOps
	) {
		Optional<? extends HolderLookup.RegistryLookup<T>> lookupOpt = serverRegistries.lookup(registryKey);
		if (lookupOpt.isEmpty()) {
			return PackedRegistry.EMPTY;
		}
		HolderLookup.RegistryLookup<T> lookup = lookupOpt.get();

		Map<Identifier, Tag> entries = new LinkedHashMap<>();
		lookup.listElements().forEach(holder -> {
			Identifier id = holder.key().identifier();
			try {
				DataResult<Tag> encoded = codec.encodeStart(encodeOps, holder.value());
				encoded.ifSuccess(tag -> entries.put(id, tag))
					.ifError(error -> LOGGER.debug("Failed to encode {} {}: {}", registryKey.identifier(), id, error.message()));
			} catch (RuntimeException e) {
				LOGGER.debug("Failed to encode {} {}", registryKey.identifier(), id, e);
			}
		});

		Map<Identifier, List<Identifier>> tags = new LinkedHashMap<>();
		try {
			lookup.listTags().forEach(tagSet -> {
				List<Identifier> elementIds = tagSet.stream()
					.map(Holder::unwrapKey)
					.flatMap(Optional::stream)
					.map(ResourceKey::identifier)
					.filter(entries::containsKey)
					.toList();
				tags.put(tagSet.key().location(), elementIds);
			});
		} catch (UnsupportedOperationException ignored) {
			// Some synthetic lookups (such as RegistrySetBuilder) do not support listing tags.
		}

		return new PackedRegistry(entries, tags);
	}

	private static PackedRegistry packReferencedPredicates(
		HolderLookup.Provider serverRegistries,
		PackedRegistry intProviders,
		PackedRegistry floatProviders,
		RegistryOps<Tag> encodeOps
	) {
		Optional<? extends HolderLookup.RegistryLookup<LootItemCondition>> predicateLookupOpt = serverRegistries.lookup(Registries.PREDICATE);
		if (predicateLookupOpt.isEmpty()) {
			return PackedRegistry.EMPTY;
		}
		HolderLookup.RegistryLookup<LootItemCondition> predicateLookup = predicateLookupOpt.get();

		Set<ResourceKey<LootItemCondition>> pendingKeys = new LinkedHashSet<>();
		Set<ResourceKey<LootItemCondition>> visitedKeys = new LinkedHashSet<>();
		Set<TagKey<LootItemCondition>> pendingTags = new LinkedHashSet<>();
		Set<TagKey<LootItemCondition>> visitedTags = new LinkedHashSet<>();

		if (predicateLookup.get(LootPredicates.FAST_FURNACE).isPresent()) {
			pendingKeys.add(LootPredicates.FAST_FURNACE);
		}

		HolderGetter<LootItemCondition> recordingPredicateGetter = new HolderGetter<>() {
			@Override
			public Optional<Holder.Reference<LootItemCondition>> get(ResourceKey<LootItemCondition> resourceKey) {
				if (!visitedKeys.contains(resourceKey)) {
					pendingKeys.add(resourceKey);
				}
				return predicateLookup.get(resourceKey);
			}

			@Override
			public Optional<HolderSet.Named<LootItemCondition>> get(TagKey<LootItemCondition> tagKey) {
				if (!visitedTags.contains(tagKey)) {
					pendingTags.add(tagKey);
				}
				return predicateLookup.get(tagKey);
			}
		};

		HolderGetter.Provider recordingProvider = new HolderGetter.Provider() {
			@Override
			@SuppressWarnings("unchecked")
			public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> registryKey) {
				if (registryKey.equals(Registries.PREDICATE)) {
					return Optional.of((HolderGetter<T>) recordingPredicateGetter);
				}
				return serverRegistries.lookup(registryKey);
			}
		};
		RegistryOps<Tag> scanOps = recordingProvider.createSerializationContext(NbtOps.INSTANCE);

		for (Tag tag : intProviders.entries().values()) {
			scanForPredicateReferences(ContextIntProviders.DIRECT_CODEC, scanOps, tag);
		}
		for (Tag tag : floatProviders.entries().values()) {
			scanForPredicateReferences(ContextFloatProviders.DIRECT_CODEC, scanOps, tag);
		}

		Map<Identifier, Tag> entries = new LinkedHashMap<>();
		Map<Identifier, List<Identifier>> rawTags = new LinkedHashMap<>();

		while (!pendingKeys.isEmpty() || !pendingTags.isEmpty()) {
			List<TagKey<LootItemCondition>> tagsToProcess = new ArrayList<>(pendingTags);
			pendingTags.clear();
			for (TagKey<LootItemCondition> tagKey : tagsToProcess) {
				if (!visitedTags.add(tagKey)) {
					continue;
				}
				predicateLookup.get(tagKey).ifPresent(tagSet -> {
					List<Identifier> memberIds = new ArrayList<>();
					tagSet.stream()
						.map(Holder::unwrapKey)
						.flatMap(Optional::stream)
						.forEach(memberKey -> {
							memberIds.add(memberKey.identifier());
							if (!visitedKeys.contains(memberKey)) {
								pendingKeys.add(memberKey);
							}
						});
					rawTags.put(tagKey.location(), memberIds);
				});
			}

			List<ResourceKey<LootItemCondition>> keysToProcess = new ArrayList<>(pendingKeys);
			pendingKeys.clear();
			for (ResourceKey<LootItemCondition> key : keysToProcess) {
				if (!visitedKeys.add(key)) {
					continue;
				}
				predicateLookup.get(key).ifPresent(holder -> {
					Identifier id = key.identifier();
					try {
						DataResult<Tag> encoded = LootItemCondition.DIRECT_CODEC.encodeStart(encodeOps, holder.value());
						encoded.ifSuccess(tag -> {
								entries.put(id, tag);
								scanForPredicateReferences(LootItemCondition.DIRECT_CODEC, scanOps, tag);
							})
							.ifError(error -> LOGGER.debug("Failed to encode predicate {}: {}", id, error.message()));
					} catch (RuntimeException e) {
						LOGGER.debug("Failed to encode predicate {}", id, e);
					}
				});
			}
		}

		Map<Identifier, List<Identifier>> tags = new LinkedHashMap<>();
		rawTags.forEach((tagId, memberIds) -> {
			List<Identifier> validMembers = memberIds.stream()
				.filter(entries::containsKey)
				.toList();
			tags.put(tagId, validMembers);
		});

		return new PackedRegistry(entries, tags);
	}

	private static <T> void scanForPredicateReferences(Codec<T> codec, RegistryOps<Tag> scanOps, Tag tag) {
		try {
			codec.parse(scanOps, tag);
		} catch (RuntimeException e) {
			LOGGER.debug("Failed to scan serialized fuel provider for predicate references", e);
		}
	}

	private static <T> Map<ResourceKey<T>, Tag> toResourceKeyMap(
		ResourceKey<? extends Registry<T>> registryKey,
		Map<Identifier, Tag> entries
	) {
		Map<ResourceKey<T>, Tag> result = new LinkedHashMap<>(entries.size());
		entries.forEach((id, tag) -> result.put(ResourceKey.create(registryKey, id), tag));
		return result;
	}

	private static <T> Set<TagKey<T>> toTagKeySet(
		ResourceKey<? extends Registry<T>> registryKey,
		Set<Identifier> tagIds
	) {
		Set<TagKey<T>> result = new LinkedHashSet<>(tagIds.size());
		for (Identifier id : tagIds) {
			result.add(TagKey.create(registryKey, id));
		}
		return result;
	}

	private static <T> HolderGetter<T> createRestrictedGetter(
		HolderGetter<T> delegate,
		Set<ResourceKey<T>> allowedKeys,
		Set<TagKey<T>> allowedTags
	) {
		return new HolderGetter<>() {
			@Override
			public Optional<Holder.Reference<T>> get(ResourceKey<T> resourceKey) {
				if (!allowedKeys.contains(resourceKey)) {
					return Optional.empty();
				}
				return delegate.get(resourceKey);
			}

			@Override
			public Optional<HolderSet.Named<T>> get(TagKey<T> tagKey) {
				if (!allowedTags.contains(tagKey)) {
					return Optional.empty();
				}
				return delegate.get(tagKey);
			}
		};
	}

	private static <T> DecodePassResult<T> decodeEntries(
		Map<ResourceKey<T>, Tag> encodedEntries,
		Codec<T> codec,
		RegistryOps<Tag> decodeOps,
		Set<ResourceKey<?>> loggedFailures
	) {
		Map<ResourceKey<T>, T> decoded = new LinkedHashMap<>(encodedEntries.size());
		List<ResourceKey<T>> failed = new ArrayList<>();

		for (Map.Entry<ResourceKey<T>, Tag> entry : encodedEntries.entrySet()) {
			ResourceKey<T> key = entry.getKey();
			try {
				DataResult<T> parsed = codec.parse(decodeOps, entry.getValue());
				Optional<T> value = parsed.result();
				if (value.isPresent()) {
					decoded.put(key, value.get());
				} else {
					failed.add(key);
					if (loggedFailures.add(key)) {
						String errorMessage = parsed.error()
							.map(DataResult.Error::message)
							.orElse("unknown error");
						LOGGER.debug("Skipping synced cooking fuel entry {} ({}): {}", key.identifier(), key.registry(), errorMessage);
					}
				}
			} catch (RuntimeException e) {
				failed.add(key);
				if (loggedFailures.add(key)) {
					LOGGER.debug("Skipping synced cooking fuel entry {} ({})", key.identifier(), key.registry(), e);
				}
			}
		}

		return new DecodePassResult<>(decoded, failed);
	}

	private static <T> void finalizeRegistry(
		MappedRegistry<T> registry,
		Map<ResourceKey<T>, T> decodedEntries,
		Map<Identifier, List<Identifier>> encodedTags
	) {
		decodedEntries.forEach((key, value) -> registry.register(key, value, RegistrationInfo.BUILT_IN));
		registry.bindAllTagsToEmpty();
		if (!encodedTags.isEmpty()) {
			Map<TagKey<T>, List<Holder<T>>> boundTags = new LinkedHashMap<>(encodedTags.size());
			ResourceKey<? extends Registry<T>> registryKey = registry.key();
			encodedTags.forEach((tagId, elementIds) -> {
				TagKey<T> tagKey = TagKey.create(registryKey, tagId);
				List<Holder<T>> holders = elementIds.stream()
					.map(id -> ResourceKey.create(registryKey, id))
					.map(registry::get)
					.flatMap(Optional::stream)
					.<Holder<T>>map(holder -> holder)
					.toList();
				boundTags.put(tagKey, holders);
			});
			registry.bindTags(boundTags);
		}
		registry.freeze();
	}

	private record DecodePassResult<T>(
		Map<ResourceKey<T>, T> decoded,
		List<ResourceKey<T>> failed
	) {
	}
}
