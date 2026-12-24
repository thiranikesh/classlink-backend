package me.thirannikesh.classlink.tenant;

import java.util.function.Supplier;

/**
 * Holds the institute the current thread is working for.
 * It must be set before a transaction opens, because Hibernate reads it at that point.
 */
public final class TenantContext {

	private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

	private TenantContext() {
	}

	/** Returns the current institute, or null when none is set. */
	public static Long get() {
		return CURRENT.get();
	}

	public static long require() {
		Long instituteId = CURRENT.get();
		if (instituteId == null) {
			throw new IllegalStateException("No institute is set for this operation");
		}
		return instituteId;
	}

	/** Runs the work for one institute, then restores whatever was set before. */
	public static <T> T callAs(long instituteId, Supplier<T> work) {
		Long previous = CURRENT.get();
		CURRENT.set(instituteId);
		try {
			return work.get();
		} finally {
			if (previous == null) {
				CURRENT.remove();
			} else {
				CURRENT.set(previous);
			}
		}
	}

	public static void runAs(long instituteId, Runnable work) {
		callAs(instituteId, () -> {
			work.run();
			return null;
		});
	}
}
