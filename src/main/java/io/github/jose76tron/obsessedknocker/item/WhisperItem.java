package io.github.jose76tron.obsessedknocker.item;

import io.github.jose76tron.obsessedknocker.menu.MenuService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * "The Whisper": using it from anywhere opens the Knocker dialogue menu.
 */
public class WhisperItem extends Item {
	public WhisperItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
			MenuService.openMenu(serverPlayer, 1);
			return InteractionResult.SUCCESS_SERVER;
		}
		return InteractionResult.SUCCESS;
	}
}
