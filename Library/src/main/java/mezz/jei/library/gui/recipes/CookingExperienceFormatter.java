package mezz.jei.library.gui.recipes;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class CookingExperienceFormatter {
	private CookingExperienceFormatter() {
	}

	public static String format(float experience) {
		String value = Float.toString(experience);
		// Keep ordinary labels (including 1.0) as they are.
		if (value.contains("E")) {
			return new BigDecimal(value).stripTrailingZeros().toPlainString();
		}
		return value;
	}

	public static String format(float experience, int maxDecimalPlaces) {
		if (maxDecimalPlaces < 0) {
			throw new IllegalArgumentException("maxDecimalPlaces must be non-negative");
		}
		if (!Float.isFinite(experience)) {
			return Float.toString(experience);
		}

		// Widening the float to a double first would introduce extra digits.
		BigDecimal value = new BigDecimal(Float.toString(experience));
		if (value.scale() > maxDecimalPlaces) {
			BigDecimal rounded = value.setScale(maxDecimalPlaces, RoundingMode.HALF_UP);
			if (rounded.signum() == 0 && value.signum() != 0) {
				// A small reward should never look like no reward.
				String limit = BigDecimal.ONE.movePointLeft(maxDecimalPlaces).toPlainString();
				if (value.signum() > 0) {
					return "<" + limit;
				}
				return ">-" + limit;
			}
			value = rounded;
		}
		return value.stripTrailingZeros().toPlainString();
	}
}
