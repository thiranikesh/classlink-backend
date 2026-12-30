package me.thirannikesh.classlink.common;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Amounts are always written as Rs. 2,000.00 */
public final class Money {

	private Money() {
	}

	public static String format(BigDecimal amount) {
		// A new one each time, because DecimalFormat cannot be shared between threads.
		return "Rs. " + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH)).format(amount);
	}
}
