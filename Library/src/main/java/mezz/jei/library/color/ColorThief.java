package mezz.jei.library.color;

/*
 * Java Color Thief
 * by Sven Woltmann, Fonpit AG
 *
 * https://www.androidpit.com
 * https://www.androidpit.de
 * https://github.com/mezz/color-thief-java/tree/b12f9a87e
 *
 * License
 * -------
 * Creative Commons Attribution 2.5 License:
 * http://creativecommons.org/licenses/by/2.5/
 *
 * Thanks
 * ------
 * Lokesh Dhakar - for the original Color Thief JavaScript version
 * available at http://lokeshdhakar.com/projects/color-thief/
 */

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

public class ColorThief {
	private static final int MIN_QUALITY = 1;

	/**
	 * Use the median cut algorithm to cluster similar colors.
	 *
	 * @param sourceImage the source image
	 * @param colorCount  the maximum number of colors returned. The palette may contain fewer
	 *                    colors if the image cannot be split into more color clusters.
	 * @param quality     1 is the highest quality setting. There is a trade-off between
	 *                    quality and speed. The bigger the number, the faster the palette
	 *                    generation but the greater the likelihood that colors will be missed.
	 * @param ignoreWhite if <code>true</code>, white pixels are ignored
	 * @return the palette as array of RGB arrays
	 * @throws IllegalArgumentException if quality is less than 1
	 */
	public static int[][] getPalette(NativeImage sourceImage, int colorCount, int quality, boolean ignoreWhite) {
		MMCQ.CMap cmap = getColorMap(sourceImage, colorCount, quality, ignoreWhite);
		if (cmap == null) {
			return new int[0][0];
		}
		return cmap.palette();
	}

	/**
	 * Use the median cut algorithm to cluster similar colors.
	 *
	 * @param sourceImage the source image
	 * @param colorCount  the maximum number of colors returned. The palette may contain fewer
	 *                    colors if the image cannot be split into more color clusters.
	 * @param quality     1 is the highest quality setting. There is a trade-off between
	 *                    quality and speed. The bigger the number, the faster the palette
	 *                    generation but the greater the likelihood that colors will be missed.
	 * @param ignoreWhite if <code>true</code>, white pixels are ignored
	 * @return the color map
	 * @throws IllegalArgumentException if quality is less than 1
	 */
	public static MMCQ.@Nullable CMap getColorMap(NativeImage sourceImage, int colorCount, int quality, boolean ignoreWhite) {
		validateQuality(quality);
		if (sourceImage.format() == NativeImage.Format.RGBA) {
			int[][] pixelArray = getPixels(sourceImage, quality, ignoreWhite);
			// Send array to quantize function which clusters values using median
			// cut algorithm
			return MMCQ.quantize(pixelArray, colorCount);
		}
		return null;
	}

	/**
	 * Gets the image's pixels via BufferedImage.getRaster().getDataBuffer().
	 * Fast, but doesn't work for all color models.
	 *
	 * @param sourceImage the source image
	 * @param quality     1 is the highest quality setting. There is a trade-off between
	 *                    quality and speed. The bigger the number, the faster the palette
	 *                    generation but the greater the likelihood that colors will be missed.
	 * @param ignoreWhite if <code>true</code>, white pixels are ignored
	 * @return an array of pixels (each an RGB int array)
	 */
	private static int[][] getPixels(NativeImage sourceImage, int quality, boolean ignoreWhite) {
		int width = sourceImage.getWidth();
		int height = sourceImage.getHeight();
		int pixelCount = width * height;

		// Store the RGB values in an array format suitable for quantize function

		// numRegardedPixels must be rounded up to avoid an
		// ArrayIndexOutOfBoundsException if all pixels are good.
		int numRegardedPixels = (pixelCount + quality - 1) / quality;

		int numUsedPixels = 0;
		int[][] pixelArray = new int[numRegardedPixels][];

		int i = 0;
		while (i < pixelCount) {
			int x = i % width;
			int y = i / width;
			int pixel = sourceImage.getPixel(x, y);
			int a = ARGB.alpha(pixel);
			int b = ARGB.blue(pixel);
			int g = ARGB.green(pixel);
			int r = ARGB.red(pixel);
			// If pixel is mostly opaque and not white
			if (a >= 125 && !(ignoreWhite && r > 250 && g > 250 && b > 250)) {
				pixelArray[numUsedPixels] = new int[]{r, g, b};
				numUsedPixels++;
				i += quality;
			} else {
				i++;
			}
		}
		// trim the array
		return Arrays.copyOfRange(pixelArray, 0, numUsedPixels);
	}

	private static void validateQuality(int quality) {
		if (quality < MIN_QUALITY) {
			throw new IllegalArgumentException("quality must be at least " + MIN_QUALITY);
		}
	}
}
