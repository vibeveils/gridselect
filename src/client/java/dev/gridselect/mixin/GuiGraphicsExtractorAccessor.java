package dev.gridselect.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a screen that uses its own GUI scale hand its widgets a matching mouse position. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {
	@Accessor("mouseX")
	int gridselect$getMouseX();

	@Mutable
	@Accessor("mouseX")
	void gridselect$setMouseX(int mouseX);

	@Accessor("mouseY")
	int gridselect$getMouseY();

	@Mutable
	@Accessor("mouseY")
	void gridselect$setMouseY(int mouseY);
}
