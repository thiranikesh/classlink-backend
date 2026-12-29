package me.thirannikesh.classlink.service.impl.chat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.exception.LimitReachedException;

/** Limits how many messages one person sends in a minute. Kept in memory, which is enough for one server. */
@Component
@RequiredArgsConstructor
class MessageLimiter {

	private static final int PER_MINUTE = 20;
	private static final Duration MINUTE = Duration.ofMinutes(1);

	private final Clock clock;
	private final Map<Long, Deque<Instant>> recent = new HashMap<>();

	synchronized void count(long userId) {
		Instant now = clock.instant();
		recent.values().forEach(times -> times.removeIf(time -> !time.isAfter(now.minus(MINUTE))));
		recent.values().removeIf(Deque::isEmpty);
		Deque<Instant> own = recent.computeIfAbsent(userId, id -> new ArrayDeque<>());
		if (own.size() >= PER_MINUTE) {
			throw new LimitReachedException("MESSAGE_LIMIT", "Too many messages. Wait a minute", MINUTE);
		}
		own.add(now);
	}
}
