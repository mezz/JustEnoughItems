package mezz.jei.test.client;

import com.mojang.datafixers.util.Either;
import mezz.jei.common.platform.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Compares the text widths and spacing rendered for the same item by inventory slots and JEI. */
public final class ItemTooltipWrappingTest {
	private ItemTooltipWrappingTest() {
	}

	public static void run(Minecraft client) {
		run(client, List.of());
	}

	public static void run(Minecraft client, List<Component> addonLines) {
		ItemStack stack = new ItemStack(Items.STONE);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("A long name for a block of polished stone"));
		stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("A line of lore that wraps inside an inventory tooltip."))));
		for (boolean split : List.of(true, false)) {
			stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(split, false, TooltipDisplay.DEFAULT.hiddenComponents()));
			List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(client, stack));
			int imageIndex = lines.size();
			lines.add(Component.empty());
			lines.add(Component.literal("JEI footer"));
			List<Component> expectedLines = new ArrayList<>(lines);
			expectedLines.addAll(addonLines);
			Tooltip inventoryTooltip = Tooltip.createForItem(expectedLines, stack);
			var expected = new TooltipGraphics(client);
			expected.setTooltipForNextFrame(client.font, inventoryTooltip.toCharSequence(client), inventoryTooltip.component(),
				DefaultTooltipPositioner.INSTANCE, 4, 4, false, inventoryTooltip.style(), inventoryTooltip.linesBeforeExtraSpace(client));
			expected.extractDeferredElements();

			List<Either<FormattedText, TooltipComponent>> elements = lines.stream()
				.<Either<FormattedText, TooltipComponent>>map(Either::left)
				.collect(Collectors.toCollection(ArrayList::new));
			assertRenderedLines(client, stack, split, elements, expected);

			// Bookmark tooltips can add images and empty spacers between lore and a JEI footer.
			var image = new BundleTooltip(BundleContents.EMPTY);
			elements.add(imageIndex, Either.right(image));
			elements.add(imageIndex + 2, Either.right(image));
			int wrappedImageIndex = Tooltip.createForItem(lines.subList(0, imageIndex), stack).toCharSequence(client).size();
			List<ClientTooltipComponent> components = inventoryTooltip.toCharSequence(client).stream()
				.map(ClientTooltipComponent::create)
				.collect(Collectors.toCollection(ArrayList::new));
			components.add(wrappedImageIndex, ClientTooltipComponent.create(image));
			components.add(wrappedImageIndex + 2, ClientTooltipComponent.create(image));
			var expectedWithImage = new TooltipGraphics(client);
			expectedWithImage.tooltip(client.font, components, 4, 4, DefaultTooltipPositioner.INSTANCE, inventoryTooltip.style(), inventoryTooltip.linesBeforeExtraSpace(client));
			assertRenderedLines(client, stack, split, elements, expectedWithImage);
		}
		assertNonItemTooltipFits(client);
	}

	private static void assertNonItemTooltipFits(Minecraft client) {
		int screenWidth = 240;
		var graphics = new TooltipGraphics(client, screenWidth);
		var text = Component.literal("A tooltip for a non-item ingredient. ".repeat(8));
		List<Either<FormattedText, TooltipComponent>> elements = List.of(Either.left(text));

		Services.PLATFORM.getRenderHelper().renderTooltip(graphics, elements, screenWidth / 2, 4, client.font, ItemStack.EMPTY);
		graphics.extractDeferredElements();

		if (graphics.lines.size() < 2 || graphics.lines.stream().anyMatch(line -> line.x() < 0 || line.x() + line.width() > screenWidth)) {
			throw new AssertionError("Expected the non-item tooltip text to wrap within the GUI, got " + graphics.lines);
		}
	}

	private static void assertRenderedLines(Minecraft client, ItemStack stack, boolean split, List<Either<FormattedText, TooltipComponent>> elements, TooltipGraphics expected) {
		var actual = new TooltipGraphics(client);
		var original = List.copyOf(elements);
		Services.PLATFORM.getRenderHelper().renderTooltip(actual, elements, 4, 4, client.font, stack);
		actual.extractDeferredElements();
		ClientTooltipPositioner shifted = (w, h, x, y, tw, th) -> new Vector2i(DefaultTooltipPositioner.INSTANCE.positionTooltip(w, h, x, y, tw, th)).add(5, 7);
		var positioned = new TooltipGraphics(client);
		Services.PLATFORM.getRenderHelper().renderTooltip(positioned, elements, 4, 4, client.font, stack, shifted);
		var shiftedLines = expected.lines.stream().map(line -> new Line(line.x() + 5, line.y() + 7, line.width())).toList();
		if (!positioned.lines.equals(shiftedLines)) {
			throw new AssertionError("JEI positioned tooltip lines differ with split_lines=" + split + ": " + positioned.lines + " vs " + shiftedLines);
		}
		if (!elements.equals(original)) {
			throw new AssertionError("Rendering changed the tooltip elements supplied by JEI");
		}
		if (expected.lines.isEmpty() || !actual.lines.equals(expected.lines)) {
			throw new AssertionError("JEI and inventory tooltip lines differ with split_lines=" + split + ": " + actual.lines + " vs " + expected.lines);
		}
	}

	private record Line(int x, int y, int width) {
	}

	private static final class TooltipGraphics extends GuiGraphicsExtractor {
		private final List<Line> lines = new ArrayList<>();
		private final int screenWidth;

		private TooltipGraphics(Minecraft client) {
			this(client, client.getWindow().getGuiScaledWidth());
		}

		private TooltipGraphics(Minecraft client, int screenWidth) {
			super(client, new GuiRenderState(), 4, 4);
			this.screenWidth = screenWidth;
		}

		@Override
		public int guiWidth() {
			return screenWidth;
		}

		@Override
		public void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
			lines.add(new Line(x, y, font.width(text)));
		}
	}
}
