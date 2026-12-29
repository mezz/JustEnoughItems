package mezz.jei.gui.overlay.ingredients;

import mezz.jei.common.util.ImmutableRect2i;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IngredientGridSlotCountTest {
	private static final int WIDTH = IngredientGridLayout.INGREDIENT_WIDTH;
	private static final int HEIGHT = IngredientGridLayout.INGREDIENT_HEIGHT;

	@Test
	void distinguishesTouchingFromOnePixelOfOverlapOnAllSidesAndCorners() {
		var grid = new ImmutableRect2i(0, 0, WIDTH, HEIGHT);
		for (int x : new int[]{-2, 0, WIDTH + 1}) {
			for (int y : new int[]{-2, 0, HEIGHT + 1}) {
				if (x == 0 && y == 0) {
					continue;
				}
				var inside = new ImmutableRect2i(x, y, 1, 1);
				var outside = new ImmutableRect2i(x + Integer.signum(x), y + Integer.signum(y), 1, 1);
				assertEquals(0, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of(inside)), inside::toString);
				assertEquals(1, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of(outside)), outside::toString);
			}
		}
	}

	@Test
	void ignoresEmptyAndDistantExclusions() {
		var grid = new ImmutableRect2i(0, 0, 3 * WIDTH, 2 * HEIGHT);
		assertEquals(0, IngredientGridLayout.calculateAvailableSlotCount(ImmutableRect2i.EMPTY, Set.of(grid)));
		assertEquals(6, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of(
			new ImmutableRect2i(1, 1, 0, HEIGHT),
			new ImmutableRect2i(1, 1, WIDTH, 0),
			new ImmutableRect2i(-3 * WIDTH, 0, WIDTH, HEIGHT),
			new ImmutableRect2i(0, 4 * HEIGHT, WIDTH, HEIGHT)
		)));
	}

	@Test
	void countsOverlappingExclusionsOnceAndIncludesPartialCells() {
		var grid = new ImmutableRect2i(-WIDTH, -HEIGHT, WIDTH + 1, HEIGHT + 1);
		assertEquals(4, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of()));
		assertEquals(3, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of(
			new ImmutableRect2i(WIDTH - 1, HEIGHT - 1, 4, 4),
			new ImmutableRect2i(WIDTH, HEIGHT, 1, 1)
		)));
	}

	@Test
	void clipsExclusionsThatCoverTheEntireGrid() {
		var grid = new ImmutableRect2i(0, 0, 9 * WIDTH, 16 * HEIGHT);
		var cover = new ImmutableRect2i(-WIDTH, -HEIGHT, 11 * WIDTH, 18 * HEIGHT);
		assertEquals(0, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of(cover, grid)));
	}

	@Test
	void countsBlockedCellsAcrossWordBoundaries() {
		for (int columns = 63; columns <= 65; columns++) {
			var grid = new ImmutableRect2i(0, 0, columns * WIDTH, 2 * HEIGHT);
			// The two rightmost cells in each row, just inside the grid.
			var end = new ImmutableRect2i((columns - 1) * WIDTH, 0, 1, 2 * HEIGHT);
			assertEquals(2 * columns - 4, IngredientGridLayout.calculateAvailableSlotCount(grid, Set.of(end)));
		}
	}

	@Test
	void matchesTheRenderedSlotsForOffsetGridsAndExclusions() {
		Random random = new Random(4427);
		for (int i = 0; i < 1000; i++) {
			ImmutableRect2i area = new ImmutableRect2i(
				random.nextInt(240) - 60, random.nextInt(160) - 40,
				random.nextInt(21 * WIDTH), random.nextInt(21 * HEIGHT)
			);
			Set<ImmutableRect2i> exclusions = new HashSet<>();
			for (int j = 0; j < i % 40; j++) {
				exclusions.add(new ImmutableRect2i(
					random.nextInt(520) - 80, random.nextInt(490) - 70,
					random.nextInt(120), random.nextInt(95)
				));
			}
			long expected = IngredientGridLayout.calculateSlots(area, exclusions, null, 0).stream()
				.filter(slot -> !slot.blocked())
				.count();
			assertEquals(expected, IngredientGridLayout.calculateAvailableSlotCount(area, exclusions), "grid " + i + ": " + area);
		}
	}
}
