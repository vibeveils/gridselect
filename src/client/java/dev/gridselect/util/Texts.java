package dev.gridselect.util;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class Texts {
	private Texts() {
	}

	/** Splits a component on line breaks, keeping each piece's style (used for server MOTDs). */
	public static List<Component> lines(Component text) {
		List<Component> lines = new ArrayList<>();
		MutableComponent[] current = {Component.empty()};
		text.visitWithoutResult((style, content) -> {
			String[] parts = content.split("\n", -1);
			for (int i = 0; i < parts.length; i++) {
				if (i > 0) {
					lines.add(current[0]);
					current[0] = Component.empty();
				}
				if (!parts[i].isEmpty()) {
					current[0].append(Component.literal(parts[i]).withStyle(style));
				}
			}
			return Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		lines.add(current[0]);
		lines.removeIf(line -> line.getString().isBlank());
		return lines;
	}
}
