package mezz.jei.test;

import mezz.jei.library.gui.recipes.CookingExperienceFormatter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CookingExperienceFormatterTest {
	@Test
	void expandsScientificNotationButKeepsOrdinaryLabels() {
		assertEquals("0.0001", CookingExperienceFormatter.format(0.0001f));
		assertEquals("0.00000123", CookingExperienceFormatter.format(1.23e-6f));
		assertEquals("10000000", CookingExperienceFormatter.format(1e7f));
		assertEquals("0.7", CookingExperienceFormatter.format(0.7f));
		assertEquals("1.0", CookingExperienceFormatter.format(1.0f));
	}

	@Test
	void roundsWithoutPaddingOrIntroducingExtraDigits() {
		assertEquals("0.0002", CookingExperienceFormatter.format(0.000200000001f, 4));
		assertEquals("0.13", CookingExperienceFormatter.format(0.125f, 2));
		assertEquals("0.1", CookingExperienceFormatter.format(0.1f, Integer.MAX_VALUE));
		assertEquals("2", CookingExperienceFormatter.format(1.5f, 0));
		assertThrows(IllegalArgumentException.class, () -> CookingExperienceFormatter.format(1.0f, -1));
	}

	@Test
	void distinguishesSmallRewardsFromZero() {
		assertEquals("<0.01", CookingExperienceFormatter.format(0.0001f, 2));
		assertEquals(">-0.01", CookingExperienceFormatter.format(-0.0001f, 2));
		assertEquals("0.01", CookingExperienceFormatter.format(0.005f, 2));
		assertEquals("<1", CookingExperienceFormatter.format(0.1f, 0));
		assertEquals("0", CookingExperienceFormatter.format(0.0f, 0));
	}
}
