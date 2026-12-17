package pwt.carpet.mixin;

import carpet.patches.EntityPlayerMPFake;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;

@Mixin(InventoryChangeTrigger.class)
public abstract class InventoryChangeTriggerMixin {
	@Inject(
		method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void pwt$skipFakePlayerInventoryChangeTrigger(
		ServerPlayer player,
		Inventory inventory,
		ItemStack stack,
		CallbackInfo ci
	) {
		if (PwtCarpetSettings.disableFakePlayerInventoryChangeTrigger && player instanceof EntityPlayerMPFake) {
			ci.cancel();
		}
	}
}
