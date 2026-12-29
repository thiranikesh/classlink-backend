package me.thirannikesh.classlink.dto.response.progress;

import java.math.BigDecimal;
import java.util.List;

/**
 * One student's progress in one class, from published marks only. Marks are percentages. They are null while there is
 * nothing to calculate them from. The change compares the latest mark with the average of the earlier ones.
 */
public record ProgressRow(long studentId, String studentNo, String fullName, BigDecimal average, BigDecimal latest,
		BigDecimal change, int taken, int missed, List<HelpReason> reasons) {
}
