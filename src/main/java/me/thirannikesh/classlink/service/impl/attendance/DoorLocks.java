package me.thirannikesh.classlink.service.impl.attendance;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse.Lock;
import me.thirannikesh.classlink.entity.attendance.Attendance;
import me.thirannikesh.classlink.entity.attendance.AttendanceStatus;
import me.thirannikesh.classlink.entity.attendance.DoorPass;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentStatus;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.attendance.AttendanceRepository;
import me.thirannikesh.classlink.repository.attendance.DoorPassRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository.FeeRow;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.impl.fee.FeeServiceImpl;

/**
 * Decides whether a student is kept out for late fees or absences (ATT-16, ATT-17). Nothing is stored, so paying opens
 * the door at once. The caller has locked the institute.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class DoorLocks {

	private final DoorPassRepository passes;
	private final AttendanceRepository attendances;
	private final FeeRecordRepository fees;
	private final StudentRepository students;
	private final InstituteSettingRepository settings;
	private final UserAccountRepository users;
	private final AuditService audit;
	private final Clock clock;

	/** The class the student is coming to does not count as an absence. Give null when there is none. */
	public Optional<Lock> find(Student student, Long enteringSessionId) {
		InstituteSetting setting = settings.findCurrent().orElseGet(InstituteSetting::new);
		if (!setting.isFeeLockEnabled() && !setting.isAbsenceLockEnabled()) {
			return Optional.empty();
		}
		LocalDate today = LocalDates.today(clock);
		LocalDateTime lastPass = passes.findFirstByStudentOrderByGivenAtDescIdDesc(student).map(DoorPass::getGivenAt)
				.orElse(null);
		if (lastPass != null && lastPass.toLocalDate().equals(today)) {
			return Optional.empty();
		}
		BigDecimal overdue = setting.isFeeLockEnabled() ? findLateFees(student, today, setting.getFeeLockDays()) : null;
		Integer absences = setting.isAbsenceLockEnabled()
				&& wasAbsent(student, setting.getAbsenceLockCount(), lastPass, enteringSessionId)
						? setting.getAbsenceLockCount() : null;
		return overdue == null && absences == null ? Optional.empty() : Optional.of(new Lock(overdue, absences));
	}

	/** Everything overdue, or null when no fee is late enough to lock the door. */
	private BigDecimal findLateFees(Student student, LocalDate today, int days) {
		List<FeeRow> overdue = fees.findOverdue(student.getId(), today);
		boolean locked = overdue.stream().anyMatch(row -> row.getFee().getDueDate().plusDays(days).isBefore(today));
		return locked ? overdue.stream().map(FeeServiceImpl::balance).reduce(BigDecimal.ZERO, BigDecimal::add) : null;
	}

	private boolean wasAbsent(Student student, int times, LocalDateTime after, Long enteringSessionId) {
		List<Attendance> last = attendances.findLastCounted(student, enteringSessionId, Limit.of(times));
		return last.size() == times && last.stream().allMatch(each -> each.getStatus() == AttendanceStatus.ABSENT
				&& (after == null || each.getSession().getStartsAt().isAfter(after)));
	}

	public void letIn(CurrentUser user, long studentId, String reason) {
		Student student = students.findById(studentId).filter(found -> found.getStatus() == StudentStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
		if (find(student, null).isEmpty()) {
			throw new ConflictException("STUDENT_NOT_LOCKED", "This student can already go in");
		}
		passes.save(new DoorPass(student, LocalDates.now(clock), users.getReferenceById(user.id()), reason));
		audit.record(AuditAction.STUDENT_LET_IN, "student", studentId, null,
				Map.of("student", student.getStudentNo() + " " + student.getFullName()), reason);
	}
}
