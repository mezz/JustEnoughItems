package mezz.jei.common.gui;

import com.google.common.collect.Iterators;
import com.google.common.collect.PeekingIterator;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public record TooltipLayout(List<ClientTooltipComponent> components, int titleLines) {
	public static TooltipLayout create(
		List<Either<FormattedText, TooltipComponent>> elements, Font font, ItemStack stack,
		int maxWidth, Function<TooltipComponent, ClientTooltipComponent> createImage
	) {
		Minecraft minecraft = Minecraft.getInstance();
		boolean useInventoryTooltip = !stack.isEmpty() && maxWidth <= 0 && font == minecraft.font;
		if (!stack.isEmpty() && maxWidth <= 0 && stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).splitLines()) {
			maxWidth = Tooltip.MAX_WIDTH;
		}

		if (elements.isEmpty()) {
			return new TooltipLayout(List.of(), 0);
		}
		var remaining = Iterators.peekingIterator(elements.iterator());
		List<ClientTooltipComponent> components = new ArrayList<>();
		var first = remaining.next();
		int titleLines;
		if (useInventoryTooltip && first.left().orElse(null) instanceof Component title) {
			// Keep the image gathered from addons when they replace or remove the stack's tooltip image.
			TooltipComponent image = null;
			if (remaining.hasNext()) {
				image = remaining.peek().right().orElse(null);
				if (image != null) {
					remaining.next();
				}
			}
			List<Component> text = readText(title, remaining);
			Tooltip inventory = Tooltip.createForItem(text, null, stack);
			inventory.toCharSequence(minecraft).forEach(line -> components.add(ClientTooltipComponent.create(line)));
			titleLines = inventory.linesBeforeExtraSpace(minecraft);
			if (remaining.hasNext() && text.size() > 1 && components.size() == titleLines) {
				// An empty line before a rich component still separates it from the title.
				components.add(ClientTooltipComponent.create(FormattedCharSequence.EMPTY));
			}
			if (image != null) {
				int index = Math.min(Math.max(1, titleLines), components.size());
				components.add(index, createImage.apply(image));
			}
		} else {
			addElement(components, first, font, maxWidth, createImage);
			titleLines = components.size();
		}

		while (remaining.hasNext()) {
			var element = remaining.next();
			if (useInventoryTooltip && maxWidth > 0 && element.left().orElse(null) instanceof Component line) {
				// An image can interrupt the lore. Resume inventory body wrapping after it.
				Component body = CommonComponents.joinLines(readText(line, remaining));
				addWrappedLines(components, Tooltip.splitTooltip(minecraft, body));
			} else {
				addElement(components, element, font, maxWidth, createImage);
			}
		}
		return new TooltipLayout(components, titleLines);
	}

	private static List<Component> readText(Component first, PeekingIterator<Either<FormattedText, TooltipComponent>> remaining) {
		List<Component> lines = new ArrayList<>();
		lines.add(first);
		while (remaining.hasNext() && remaining.peek().left().orElse(null) instanceof Component line) {
			lines.add(line);
			remaining.next();
		}
		return lines;
	}

	private static void addElement(
		List<ClientTooltipComponent> components, Either<FormattedText, TooltipComponent> element,
		Font font, int maxWidth, Function<TooltipComponent, ClientTooltipComponent> createImage
	) {
		element.ifLeft(text -> {
				if (maxWidth > 0) {
					addWrappedLines(components, font.split(text, maxWidth));
				} else {
					components.add(ClientTooltipComponent.create(Language.getInstance().getVisualOrder(text)));
				}
			})
			.ifRight(image -> components.add(createImage.apply(image)));
	}

	private static void addWrappedLines(List<ClientTooltipComponent> components, List<FormattedCharSequence> lines) {
		if (lines.isEmpty()) {
			components.add(ClientTooltipComponent.create(FormattedCharSequence.EMPTY));
		} else {
			lines.forEach(line -> components.add(ClientTooltipComponent.create(line)));
		}
	}

	public int linesBeforeExtraSpace(ItemStack stack, @Nullable ClientTooltipPositioner positioner) {
		if (!stack.isEmpty()) {
			return titleLines;
		}
		if (positioner == null) {
			return 0;
		}
		return 1;
	}
}
