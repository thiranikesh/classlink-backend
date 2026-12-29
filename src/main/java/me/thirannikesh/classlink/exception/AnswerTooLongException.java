package me.thirannikesh.classlink.exception;

import lombok.Getter;

/** The AI used all the tokens it was given without finishing. The request still counts, because it cost tokens. */
@Getter
public class AnswerTooLongException extends BusinessRuleException {

	private final int tokensIn;
	private final int tokensOut;

	public AnswerTooLongException(int tokensIn, int tokensOut) {
		super("AI_TOO_LONG", "The answer was too long. Ask for less at once");
		this.tokensIn = tokensIn;
		this.tokensOut = tokensOut;
	}
}
