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

	/** Sets the institute until the scope is closed, then restores whatever was set before. */
	public static Scope open(long instituteId) {
		Long previous = CURRENT.get();
		CURRENT.set(instituteId);
		return () -> {
			if (previous == null) {
				CURRENT.remove();
			} else {
				CURRENT.set(previous);
			}
		};
	}

	public static <T> T callAs(long instituteId, Supplier<T> work) {
		try (Scope scope = open(instituteId)) {
			return work.get();
		}
	}

	public static void runAs(long instituteId, Runnable work) {
		try (Scope scope = open(instituteId)) {
			work.run();
		}
	}

	@FunctionalInterface
	public interface Scope extends AutoCloseable {

		@Override
		void close();
	}
}
