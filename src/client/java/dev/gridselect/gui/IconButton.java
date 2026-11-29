package dev.gridselect.gui;

import dev.gridselect.util.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.DoubleSupplier;

/** A square vanilla button showing an item icon instead of text. The label is used for narration and the tooltip. */
public class IconButton extends Button.Plain {
	private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
	private static final Identifier BUTTON_HIGHLIGHTED = Identifier.withDefaultNamespace("widget/button_highlighted");
	private static final Identifier BUTTON_DISABLED = Identifier.withDefaultNamespace("widget/button_disabled");

	public enum Icon {
		LAYOUT(new ItemStack(Items.PAINTING)),
		CLASSIC(new ItemStack(Items.WRITABLE_BOOK)),
		FILTER(new ItemStack(Items.HOPPER)),
		CLEAR(new ItemStack(Items.BARRIER));

		final ItemStack stack;

		Icon(ItemStack stack) {
			this.stack = stack;
		}
	}

	private final Icon icon;
	private final DoubleSupplier uiScale;

	public IconButton(int x, int y, int size, Icon icon, Component label, DoubleSupplier uiScale, OnPress onPress) {
		super(x, y, size, size, label, onPress, Button.DEFAULT_NARRATION);
		this.icon = icon;
		this.uiScale = uiScale;
	}

	@Override
	public void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Identifier sprite = !this.active ? BUTTON_DISABLED : this.isHoveredOrFocused() ? BUTTON_HIGHLIGHTED : BUTTON;
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, this.getX(), this.getY(), this.getWidth(), this.getHeight());
		int iconSize = Math.min(16, this.getWidth() - 4);
		Draw.item(g, this.icon.stack, this.getX() + (this.getWidth() - iconSize) / 2, this.getY() + (this.getHeight() - iconSize) / 2, iconSize);

		if (this.isHoveredOrFocused()) {
			// Drawn by hand (not a widget Tooltip) so it lands in the right place under Grid Select's own GUI scale.
			double scale = this.uiScale.getAsDouble();
			g.setTooltipForNextFrame(Minecraft.getInstance().font.split(this.getMessage(), 200),
					(int) Math.round(this.getX() * scale), (int) Math.round((this.getBottom() + 14) * scale));
		}
	}
}
