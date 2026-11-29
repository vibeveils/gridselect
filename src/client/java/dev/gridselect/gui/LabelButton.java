package dev.gridselect.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** A normal vanilla text button with a tooltip that also works under Grid Select's own GUI scale. */
public class LabelButton extends Button.Plain {
	private final Supplier<Component> tooltip;
	private final DoubleSupplier uiScale;

	public LabelButton(int x, int y, int width, int height, Component message, Supplier<Component> tooltip,
			DoubleSupplier uiScale, OnPress onPress, CreateNarration narration) {
		super(x, y, width, height, message, onPress, narration);
		this.tooltip = tooltip;
		this.uiScale = uiScale;
	}

	@Override
	public void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractContents(g, mouseX, mouseY, partialTick);
		if (this.isHoveredOrFocused()) {
			double scale = this.uiScale.getAsDouble();
			g.setTooltipForNextFrame(Minecraft.getInstance().font.split(this.tooltip.get(), 220),
					(int) Math.round(this.getX() * scale), (int) Math.round((this.getBottom() + 14) * scale));
		}
	}
}
