package dev.gridselect.mixin;

import dev.gridselect.ScreenReplacer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Swaps the vanilla world / server selection screens for the grid versions whenever the game opens them,
 * no matter where they are opened from (title screen, disconnect screen, other mods...).
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen gridselect$replaceScreen(Screen screen) {
		return ScreenReplacer.replace(screen);
	}
}
