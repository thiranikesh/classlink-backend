package me.thirannikesh.classlink.entity.ai;

public enum AnswerKind {
	/** The AI answered and is sure. */
	ANSWERED,
	/** The AI answered but said that it may be wrong. */
	UNSURE,
	/** Not about the subject of the class. There is no answer. */
	OFF_TOPIC,
	/** The student seems to need help from a person. There is no answer. */
	PERSONAL
}
