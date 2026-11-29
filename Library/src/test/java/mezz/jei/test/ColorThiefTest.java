package mezz.jei.test;

import com.mojang.blaze3d.platform.NativeImage;
import mezz.jei.library.color.ColorThief;
import mezz.jei.library.color.MMCQ;
import net.minecraft.util.ARGB;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class ColorThiefTest {
	private static final int WIDTH = 4;
	private static final int HEIGHT = 4;
	private static final int CHANNEL_TOLERANCE = 4;

	@Test
	public void extractsUniformNonBlackColors() {
		assertUniformColorPalette(0xFFFF0000);
		assertUniformColorPalette(0xFF00FF00);
		assertUniformColorPalette(0xFF0000FF);
		assertUniformColorPalette(0xFF444444);
	}

	@Test
	public void extractsDistinctColorsFromSimpleImage() {
		try (NativeImage image = createImage(4, 4)) {
			fillRect(image, 0, 0, 2, 4, 0xFFFF0000);
			fillRect(image, 2, 0, 2, 4, 0xFF00FF00);

			int[][] palette = ColorThief.getPalette(image, 2, 1, false);

			Assertions.assertEquals(2, palette.length);
			assertPaletteContains(palette, 0xFFFF0000);
			assertPaletteContains(palette, 0xFF00FF00);
		}
	}

	@Test
	public void extractsDistinctColorsFromFourQuadrants() {
		try (NativeImage image = createImage(4, 4)) {
			fillRect(image, 0, 0, 2, 2, 0xFFFF0000);
			fillRect(image, 2, 0, 2, 2, 0xFF00FF00);
			fillRect(image, 0, 2, 2, 2, 0xFF0000FF);
			fillRect(image, 2, 2, 2, 2, 0xFFFFFFFF);

			int[][] palette = ColorThief.getPalette(image, 4, 1, false);

			Assertions.assertEquals(4, palette.length);
			assertPaletteContains(palette, 0xFFFF0000);
			assertPaletteContains(palette, 0xFF00FF00);
			assertPaletteContains(palette, 0xFF0000FF);
			assertPaletteContains(palette, 0xFFFFFFFF);
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2, 10, 256})
	public void doesNotInventColorsForSolidImages(int colorCount) {
		int[] sourceColors = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFF000000, 0xFFFFFFFF};
		for (int sourceColor : sourceColors) {
			try (NativeImage image = createImage(sourceColor)) {
				MMCQ.CMap colorMap = ColorThief.getColorMap(image, colorCount, 1, false);

				Assertions.assertNotNull(colorMap);
				Assertions.assertEquals(1, colorMap.size());
				int[][] palette = colorMap.palette();
				assertValidPalette(palette);
				assertColorCloseTo(sourceColor, palette[0]);
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {10, 256})
	public void doesNotInventColorsToFillRequestedPalette(int colorCount) {
		int[] sourceColors = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFF000000, 0xFFFFFFFF, 0xFF00FFFF};
		try (NativeImage image = createStripedImage(sourceColors)) {
			int[][] palette = ColorThief.getPalette(image, colorCount, 1, false);

			Assertions.assertEquals(sourceColors.length, palette.length);
			assertValidPalette(palette);
			for (int sourceColor : sourceColors) {
				assertPaletteContains(palette, sourceColor);
			}
		}
	}

	@Test
	public void preservesDistinctDarkColorsAlongsideBrightColors() {
		int[][] sourcePalettes = {
			{0xFF000000, 0xFF400000, 0xFF00F0F8},
			{0xFF000000, 0xFF400000, 0xFF00F8F0},
			{0xFF000000, 0xFF004000, 0xFFF000F8},
			{0xFF000000, 0xFF004000, 0xFFF800F0},
			{0xFF000000, 0xFF000040, 0xFFF0F800},
			{0xFF000000, 0xFF000040, 0xFFF8F000}
		};
		for (int[] sourceColors : sourcePalettes) {
			try (NativeImage image = createStripedImage(sourceColors)) {
				int[][] palette = ColorThief.getPalette(image, sourceColors.length, 1, false);

				Assertions.assertEquals(sourceColors.length, palette.length);
				assertValidPalette(palette);
				for (int sourceColor : sourceColors) {
					assertPaletteContains(palette, sourceColor);
				}
			}
		}
	}

	@Test
	public void returnsValidRgbColorsForGrayTextures() {
		try (NativeImage image = createImage(0xFFF8F8F8)) {
			fillRect(image, 0, 0, WIDTH / 2, HEIGHT, 0xFFA0A0A0);

			int[][] palette = ColorThief.getPalette(image, 10, 1, true);

			assertValidPalette(palette);
			Assertions.assertEquals(2, palette.length);
			assertPaletteContains(palette, 0xFFF8F8F8);
			assertPaletteContains(palette, 0xFFA0A0A0);
		}
	}

	@Test
	public void preservesDominantColorWhenPaletteSizeIsLimited() {
		int[] accentColors = {0xFF00FF00, 0xFF0000FF, 0xFF000000, 0xFFFFFFFF, 0xFF00FFFF};
		try (NativeImage image = createImage(16, HEIGHT)) {
			fillRect(image, 0, 0, 11, HEIGHT, 0xFFFF0000);
			for (int i = 0; i < accentColors.length; i++) {
				fillRect(image, 11 + i, 0, 1, HEIGHT, accentColors[i]);
			}

			MMCQ.CMap colorMap = ColorThief.getColorMap(image, 5, 1, false);

			Assertions.assertNotNull(colorMap);
			Assertions.assertEquals(5, colorMap.size());
			int[][] palette = colorMap.palette();
			assertValidPalette(palette);
			assertColorCloseTo(0xFFFF0000, palette[0]);
		}
	}

	@Test
	public void ignoresTransparentPixels() {
		try (NativeImage image = createImage(0x00000000)) {
			int[][] palette = ColorThief.getPalette(image, 4, 1, false);

			Assertions.assertEquals(0, palette.length);
		}
	}

	@Test
	public void ignoresPixelsBelowAlphaThreshold() {
		try (NativeImage image = createImage(2, 1)) {
			image.setPixel(0, 0, 0x7CFF0000);
			image.setPixel(1, 0, 0xFF0000FF);

			int[][] palette = ColorThief.getPalette(image, 2, 1, false);

			Assertions.assertEquals(1, palette.length);
			assertColorCloseTo(0xFF0000FF, palette[0]);
		}
	}

	@Test
	public void keepsPixelsAtAlphaThreshold() {
		try (NativeImage image = createImage(0x7DFF0000)) {
			int[][] palette = ColorThief.getPalette(image, 4, 1, false);

			Assertions.assertEquals(1, palette.length);
			assertColorCloseTo(0xFFFF0000, palette[0]);
		}
	}

	@Test
	public void ignoresWhitePixelsWhenRequested() {
		try (NativeImage image = createImage(2, 1)) {
			image.setPixel(0, 0, 0xFFFFFFFF);
			image.setPixel(1, 0, 0xFFFF0000);

			int[][] palette = ColorThief.getPalette(image, 2, 1, true);

			Assertions.assertEquals(1, palette.length);
			assertColorCloseTo(0xFFFF0000, palette[0]);
		}
	}

	@Test
	public void keepsWhitePixelsByDefault() {
		try (NativeImage image = createImage(2, 1)) {
			image.setPixel(0, 0, 0xFFFFFFFF);
			image.setPixel(1, 0, 0xFFFF0000);

			int[][] palette = ColorThief.getPalette(image, 2, 1, false);

			Assertions.assertEquals(2, palette.length);
			assertPaletteContains(palette, 0xFFFFFFFF);
			assertPaletteContains(palette, 0xFFFF0000);
		}
	}

	@Test
	public void usesQualityAsSamplingStride() {
		try (NativeImage image = createImage(4, 1)) {
			image.setPixel(0, 0, 0xFFFF0000);
			image.setPixel(1, 0, 0xFF00FF00);
			image.setPixel(2, 0, 0xFFFF0000);
			image.setPixel(3, 0, 0xFF00FF00);

			int[][] palette = ColorThief.getPalette(image, 2, 2, false);

			Assertions.assertEquals(1, palette.length);
			assertColorCloseTo(0xFFFF0000, palette[0]);
		}
	}

	@Test
	public void throwsForInvalidQuality() {
		try (NativeImage image = createImage(2, 1)) {
			Assertions.assertThrows(
				IllegalArgumentException.class,
				() -> ColorThief.getPalette(image, 2, 0, false)
			);
			Assertions.assertThrows(
				IllegalArgumentException.class,
				() -> ColorThief.getPalette(image, 2, -1, false)
			);
			Assertions.assertThrows(
				IllegalArgumentException.class,
				() -> ColorThief.getColorMap(image, 2, 0, false)
			);
		}
	}

	@Test
	public void returnsEmptyPaletteForInvalidColorCounts() {
		try (NativeImage image = createImage(0xFFFF0000)) {
			Assertions.assertEquals(0, ColorThief.getPalette(image, 0, 1, false).length);
			Assertions.assertEquals(0, ColorThief.getPalette(image, -1, 1, false).length);
			Assertions.assertEquals(0, ColorThief.getPalette(image, 257, 1, false).length);
		}
	}

	@Test
	public void returnsEmptyPaletteForUnsupportedImageFormat() {
		try (NativeImage image = new NativeImage(NativeImage.Format.LUMINANCE, WIDTH, HEIGHT, true)) {
			int[][] palette = ColorThief.getPalette(image, 4, 1, false);

			Assertions.assertEquals(0, palette.length);
		}
	}

	private static void assertUniformColorPalette(int argbColor) {
		try (NativeImage image = createImage(argbColor)) {
			int[][] palette = ColorThief.getPalette(image, 4, 1, false);

			Assertions.assertEquals(1, palette.length);
			assertColorCloseTo(argbColor, palette[0]);
		}
	}

	private static NativeImage createImage(int argbColor) {
		NativeImage image = createImage(WIDTH, HEIGHT);
		fillRect(image, 0, 0, WIDTH, HEIGHT, argbColor);
		return image;
	}

	private static NativeImage createImage(int width, int height) {
		NativeImage image = new NativeImage(width, height, false);
		fillRect(image, 0, 0, width, height, 0x00000000);
		return image;
	}

	private static NativeImage createStripedImage(int[] stripeColors) {
		NativeImage image = createImage(stripeColors.length, HEIGHT);
		for (int stripe = 0; stripe < stripeColors.length; stripe++) {
			fillRect(image, stripe, 0, 1, HEIGHT, stripeColors[stripe]);
		}
		return image;
	}

	private static void fillRect(NativeImage image, int x, int y, int width, int height, int argbColor) {
		for (int dx = 0; dx < width; dx++) {
			for (int dy = 0; dy < height; dy++) {
				image.setPixel(x + dx, y + dy, argbColor);
			}
		}
	}

	private static void assertValidPalette(int[][] palette) {
		Assertions.assertTrue(palette.length > 0);
		for (int[] color : palette) {
			Assertions.assertEquals(3, color.length);
			for (int channel : color) {
				Assertions.assertTrue(channel >= 0 && channel <= 255, () -> "Invalid RGB channel: " + channel);
			}
		}
	}

	private static void assertPaletteContains(int[][] palette, int expectedArgbColor) {
		for (int[] color : palette) {
			if (isColorCloseTo(expectedArgbColor, color)) {
				return;
			}
		}
		Assertions.fail("Expected palette to contain color close to %08X".formatted(expectedArgbColor));
	}

	private static void assertColorCloseTo(int expectedArgbColor, int[] actualColor) {
		Assertions.assertTrue(
			isColorCloseTo(expectedArgbColor, actualColor),
			() -> "Expected color close to %08X, got [%s, %s, %s]".formatted(
				expectedArgbColor,
				actualColor[0],
				actualColor[1],
				actualColor[2]
			)
		);
	}

	private static boolean isColorCloseTo(int expectedArgbColor, int[] actualColor) {
		Assertions.assertEquals(3, actualColor.length);
		return isChannelClose(ARGB.red(expectedArgbColor), actualColor[0]) &&
			isChannelClose(ARGB.green(expectedArgbColor), actualColor[1]) &&
			isChannelClose(ARGB.blue(expectedArgbColor), actualColor[2]);
	}

	private static boolean isChannelClose(int expected, int actual) {
		return Math.abs(expected - actual) <= CHANNEL_TOLERANCE;
	}
}
