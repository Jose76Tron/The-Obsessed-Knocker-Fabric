package io.github.jose76tron.obsessedknocker.registry;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.item.WhisperItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

public final class ModItems {
	public static final ResourceKey<Item> WHISPER_KEY = ResourceKey.create(Registries.ITEM, ObsessedKnocker.id("whisper"));
	public static final ResourceKey<Item> KNOCKER_SPAWN_EGG_KEY = ResourceKey.create(Registries.ITEM, ObsessedKnocker.id("knocker_spawn_egg"));

	public static final WhisperItem WHISPER = Registry.register(
			BuiltInRegistries.ITEM,
			WHISPER_KEY,
			new WhisperItem(new Item.Properties().setId(WHISPER_KEY).stacksTo(1))
	);

	public static final SpawnEggItem KNOCKER_SPAWN_EGG = Registry.register(
			BuiltInRegistries.ITEM,
			KNOCKER_SPAWN_EGG_KEY,
			new SpawnEggItem(new Item.Properties().setId(KNOCKER_SPAWN_EGG_KEY).spawns(ModEntities.KNOCKER))
	);

	public static final ResourceKey<CreativeModeTab> TAB_KEY =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, ObsessedKnocker.id("knocker"));

	public static final CreativeModeTab TAB = Registry.register(
			BuiltInRegistries.CREATIVE_MODE_TAB,
			TAB_KEY,
			FabricCreativeModeTab.builder()
					.title(Component.translatable("itemGroup.obsessedknocker.knocker"))
					.icon(() -> new ItemStack(ModItems.WHISPER))
					.displayItems((params, output) -> {
						output.accept(ModItems.WHISPER);
						output.accept(ModItems.KNOCKER_SPAWN_EGG);
					})
					.build()
	);

	private ModItems() {
	}

	public static void init() {
		// Also expose the spawn egg in the vanilla Spawn Eggs tab when available.
		CreativeModeTabEvents.modifyOutputEvent(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(KNOCKER_SPAWN_EGG));
	}
}
