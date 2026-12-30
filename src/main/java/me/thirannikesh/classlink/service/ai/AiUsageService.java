package me.thirannikesh.classlink.service.ai;

import me.thirannikesh.classlink.entity.ai.AiFeature;

/** Keeps each institute within its monthly number of AI requests. */
public interface AiUsageService {

	/** Counts the request before it is sent, so that several at once cannot pass the limit together. */
	long start(long userId, AiFeature feature);

	void finish(long usageId, int tokensIn, int tokensOut);

	/** A request without an answer is not counted. */
	void cancel(long usageId);
}
