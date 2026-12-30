package me.thirannikesh.classlink.service.impl.ai;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.exception.LimitReachedException;

/**
 * Keeps one person from using up the AI account that all institutes share (NFR-5). Failed requests count here too.
 * Kept in memory, which is enough for one server.
 */
@Component
@RequiredArgsConstructor
public class AiRequestGate {

	static final int PER_MINUTE = 5;
	static final int RUNNING_AT_ONCE = 5;
	private static final Duration MINUTE = Duration.ofMinutes(1);

	private final Clock clock;
	private final Map<Long, Deque<Instant>> recent = new HashMap<>();
	private final Set<Long> running = new HashSet<>();

	/** Runs the request, or refuses it when this person or everyone together has too many. */
	public <T> T run(long userId, Supplier<T> request) {
		enter(userId);
		try {
			return request.get();
		} finally {
			leave(userId);
		}
	}

	private synchronized void enter(long userId) {
		Instant now = clock.instant();
		recent.values().forEach(times -> times.removeIf(time -> !time.isAfter(now.minus(MINUTE))));
		recent.values().removeIf(Deque::isEmpty);
		Deque<Instant> own = recent.getOrDefault(userId, new ArrayDeque<>());
		if (running.contains(userId) || running.size() >= RUNNING_AT_ONCE || own.size() >= PER_MINUTE) {
			throw new LimitReachedException("AI_BUSY", "The AI is busy. Try again in a minute", MINUTE);
		}
		own.add(now);
		recent.put(userId, own);
		running.add(userId);
	}

	private synchronized void leave(long userId) {
		running.remove(userId);
	}
}
