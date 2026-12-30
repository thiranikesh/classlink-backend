package me.thirannikesh.classlink.service.impl.attendance;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.Money;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.dto.request.attendance.TapRequest;
import me.thirannikesh.classlink.dto.response.attendance.AttendanceResponse;
import me.thirannikesh.classlink.dto.response.attendance.AttendanceResponse.Row;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse.Lock;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse.SessionInfo;
import me.thirannikesh.classlink.dto.response.attendance.TapResult;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.attendance.Attendance;
import me.thirannikesh.classlink.entity.attendance.AttendanceMethod;
import me.thirannikesh.classlink.entity.attendance.AttendanceStatus;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.SessionStatus;
import me.thirannikesh.classlink.entity.fee.FeeStatus;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentStatus;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.attendance.AttendanceRepository;
import me.thirannikesh.classlink.repository.classes.ClassSessionRepository;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository;
import me.thirannikesh.classlink.repository.fee.FeeRecordRepository.FeeRow;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.attendance.AttendanceService;
import me.thirannikesh.classlink.service.impl.classes.ClassTexts;
import me.thirannikesh.classlink.service.impl.fee.FeeServiceImpl;
import me.thirannikesh.classlink.service.impl.notification.ParentMessages;
import me.thirannikesh.classlink.service.impl.student.StudentCards;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class AttendanceServiceImpl implements AttendanceService {

	private static final int OPENS_BEFORE_MIN = Attendance.OPENS_BEFORE_MIN;
	/** A second tap soon after arriving is a mistake, not leaving. */
	private static final int IGNORED_AFTER_ARRIVAL_MIN = 10;
	/** The next class can still be chosen on the page at once. */
	private static final int IGNORED_AFTER_LEAVING_MIN = 1;
	/** A student who forgot to tap by then is no longer marked as leaving. */
	private static final int LEAVING_ENDS_AFTER_HOURS = 3;
	/** Until then, a tap after a class means leaving it, even when another class follows. */
	private static final int FORGOTTEN_AFTER_MIN = 15;
	private static final int LEFT_EARLY_MIN = 10;

	private final AttendanceRepository attendances;
	private final ClassSessionRepository sessions;
	private final EnrolmentRepository enrolments;
	private final StudentRepository students;
	private final StudentCards cards;
	private final DoorLocks locks;
	private final FeeRecordRepository fees;
	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final UserAccountRepository users;
	private final ParentMessages parents;
	private final Clock clock;

	@Override
	@Transactional
	public TapResponse tap(CurrentUser user, TapRequest request) {
		// The same card can be tapped twice at the same moment.
		Institute institute = institutes.lockForChange(TenantContext.require()).orElseThrow();
		String code = request.code().trim();
		Optional<Student> typed = students.findByStudentNo(code);
		Student student = typed.or(() -> cards.findStudent(code))
				.filter(found -> found.getStatus() == StudentStatus.ACTIVE).orElse(null);
		if (student == null) {
			return new TapResponse(TapResult.NOT_VALID, null, null, null, null, null, null, null, null, null, false, null,
					List.of());
		}
		LocalDateTime now = LocalDates.now(clock).truncatedTo(ChronoUnit.SECONDS);
		List<Attendance> recent = attendances.findRecent(student, now.minusHours(LEAVING_ENDS_AFTER_HOURS));
		List<Attendance> valid = recent.stream().filter(Attendance::hasArrived).toList();

		Set<Long> done = valid.stream().map(each -> each.getSession().getId()).collect(Collectors.toSet());
		List<ClassSession> matching = sessions
				.findForStudent(student.getId(), now.minusDays(1), now.plusMinutes(OPENS_BEFORE_MIN + 1)).stream()
				.filter(session -> session.getStatus() != SessionStatus.CANCELLED && session.getEndsAt().isAfter(now)
						&& !session.getStartsAt().isAfter(now.plusMinutes(OPENS_BEFORE_MIN)))
				.filter(session -> !done.contains(session.getId()))
				.filter(session -> request.sessionId() == null || session.getId().equals(request.sessionId())).toList();

		// Only the newest one counts. An older class without a leaving time was forgotten, and stays that way.
		Attendance latest = valid.isEmpty() ? null : valid.get(0);
		if (latest != null && latest.getLeftAt() == null && (matching.isEmpty() || !isForgotten(latest, now))) {
			return tapInside(latest, institute, now, matching);
		}
		if (latest != null && latest.getLeftAt() != null && request.sessionId() == null
				&& latest.getLeftAt().plusMinutes(IGNORED_AFTER_LEAVING_MIN).isAfter(now)) {
			return answer(TapResult.ALREADY_MARKED, latest, false, matching);
		}
		if (matching.isEmpty()) {
			// They already left a class that is still going on.
			Optional<Attendance> left = valid.stream().filter(each -> each.getSession().getEndsAt().isAfter(now))
					.findFirst();
			return left.map(each -> answer(TapResult.ALREADY_MARKED, each, false, List.of()))
					.orElseGet(() -> withoutClass(TapResult.NO_CLASS, student, List.of()));
		}
		if (matching.size() > 1) {
			return withoutClass(TapResult.CHOOSE, student, matching);
		}
		ClassSession session = matching.get(0);
		Attendance attendance = recent.stream().filter(each -> each.getSession().getId().equals(session.getId()))
				.findFirst().orElseGet(() -> new Attendance(session, student));
		Optional<Lock> lock = locks.find(student, session.getId());
		if (lock.isPresent()) {
			return refuse(attendance, institute, now, lock.get(), users.getReferenceById(user.id()));
		}
		InstituteSetting setting = currentSetting();
		// Parents may have been told that the student is absent or outside, so they hear that it is over (ATT-10).
		boolean wasAbsent = attendance.getStatus() == AttendanceStatus.ABSENT;
		boolean wasOutside = attendance.getStatus() == AttendanceStatus.NOT_LET_IN;
		boolean late = wasAbsent || now.isAfter(session.getStartsAt().plusMinutes(setting.getLateAfterMin()));
		attendance.arrive(now, late ? AttendanceStatus.LATE : AttendanceStatus.PRESENT,
				typed.isPresent() ? AttendanceMethod.STUDENT_ID : AttendanceMethod.CARD,
				users.getReferenceById(user.id()));
		attendances.saveAndFlush(attendance);
		FeeRow fee = findFee(attendance);
		boolean told = (setting.isArrivalSmsEnabled() || wasOutside || wasAbsent && setting.isAbsenceSmsEnabled())
				&& tellParents(wasAbsent || wasOutside ? SmsEventType.STUDENT_ARRIVED_AFTER_ALL : SmsEventType.STUDENT_ARRIVED,
						attendance, institute, now, fee);
		return answer(TapResult.ARRIVED, attendance, told, List.of());
	}

	/**
	 * The class is kept as "not let in", so it does not become an absence. Parents are told once for each class, and
	 * again when it was moved to another time.
	 */
	private TapResponse refuse(Attendance attendance, Institute institute, LocalDateTime now, Lock lock,
			UserAccount operator) {
		attendance.miss(AttendanceStatus.NOT_LET_IN, operator, null);
		attendances.saveAndFlush(attendance);
		Student student = attendance.getStudent();
		ClassSession session = attendance.getSession();
		boolean told = parents.queue(SmsEventType.STUDENT_NOT_LET_IN,
				"STUDENT_NOT_LET_IN:" + session.getId() + ":" + student.getId() + ":" + session.getStartsAt(), student,
				language -> Map.of("institute", institute.getName(), "student", student.getFullName(), "class",
						session.getTuitionClass().getName(), "time", ClassTexts.time(now.toLocalTime()), "reason",
						lockText(lock, language), "phone", PhoneNumbers.local(institute.getContactPhone())));
		return answer(TapResult.NOT_LET_IN, attendance, told, lock, List.of());
	}

	private static String lockText(Lock lock, Language language) {
		List<String> reasons = new ArrayList<>();
		if (lock.overdue() != null) {
			String amount = Money.format(lock.overdue());
			reasons.add(language == Language.SI ? "ප්‍රමාද ගාස්තු: %s.".formatted(amount) : "Late fees: %s.".formatted(amount));
		}
		if (lock.absences() != null) {
			reasons.add(language == Language.SI ? "පිට පිට පන්ති %d කට පැමිණ නැත.".formatted(lock.absences())
					: "Classes missed in a row: %d.".formatted(lock.absences()));
		}
		return String.join(" ", reasons);
	}

	@Override
	@Transactional
	public void letIn(CurrentUser user, long studentId, String reason) {
		institutes.lockForChange(TenantContext.require()).orElseThrow();
		locks.letIn(user, studentId, reason);
	}

	/** The student is here for another class, so they must have left this one without a tap. */
	private static boolean isForgotten(Attendance attendance, LocalDateTime now) {
		ClassSession session = attendance.getSession();
		return session.getStatus() == SessionStatus.CANCELLED
				|| now.isAfter(session.getEndsAt().plusMinutes(FORGOTTEN_AFTER_MIN));
	}

	/** The next classes are given too, for a student who stays for another one. */
	private TapResponse tapInside(Attendance attendance, Institute institute, LocalDateTime now,
			List<ClassSession> next) {
		ClassSession session = attendance.getSession();
		if (session.getStatus() != SessionStatus.CANCELLED && now.isBefore(session.getStartsAt())
				|| now.isBefore(attendance.getArrivedAt().plusMinutes(IGNORED_AFTER_ARRIVAL_MIN))) {
			return answer(TapResult.ALREADY_MARKED, attendance, false, List.of());
		}
		attendance.setLeftAt(now);
		attendances.flush();
		boolean told = currentSetting().isDepartureSmsEnabled()
				&& tellParents(SmsEventType.STUDENT_LEFT, attendance, institute, now, null);
		return answer(TapResult.LEFT, attendance, told, next);
	}

	private boolean tellParents(SmsEventType type, Attendance attendance, Institute institute, LocalDateTime now,
			FeeRow fee) {
		Student student = attendance.getStudent();
		// The time keeps a new arrival, after the class was moved, apart from the first one.
		return parents.queue(type, type.name() + ":" + attendance.getId() + ":" + now, student,
				language -> Map.of("institute", institute.getName(), "student", student.getFullName(), "class",
						attendance.getSession().getTuitionClass().getName(), "time", ClassTexts.time(now.toLocalTime()),
						"fee", fee == null ? "" : feeText(fee, language)));
	}

	private static String feeText(FeeRow fee, Language language) {
		String month = ClassTexts.month(fee.getFee().getFeeMonth(), language);
		BigDecimal balance = FeeServiceImpl.balance(fee);
		if (balance.signum() > 0) {
			String amount = Money.format(balance);
			return language == Language.SI ? " %s ගාස්තුව: %s ගෙවීමට ඇත.".formatted(month, amount)
					: " %s fee: %s to pay.".formatted(month, amount);
		}
		if (fee.getStatus() == FeeStatus.PAID) {
			return language == Language.SI ? " %s ගාස්තුව: ගෙවා ඇත.".formatted(month) : " %s fee: paid.".formatted(month);
		}
		return language == Language.SI ? " %s ගාස්තුව: ගෙවීමට නැත.".formatted(month)
				: " %s fee: nothing to pay.".formatted(month);
	}

	/** The fee of this class for the month of this date. */
	private FeeRow findFee(Attendance attendance) {
		ClassSession session = attendance.getSession();
		return fees.findOfMonth(attendance.getStudent().getId(), session.getTuitionClass().getId(),
				session.getStartsAt().toLocalDate().withDayOfMonth(1), LocalDates.today(clock)).stream().findFirst()
				.orElse(null);
	}

	private TapResponse answer(TapResult result, Attendance attendance, boolean told, List<ClassSession> choices) {
		return answer(result, attendance, told, null, choices);
	}

	private TapResponse answer(TapResult result, Attendance attendance, boolean told, Lock lock,
			List<ClassSession> choices) {
		Student student = attendance.getStudent();
		FeeRow fee = findFee(attendance);
		return new TapResponse(result, student.getId(), student.getStudentNo(), student.getFullName(), info(attendance.getSession()),
				attendance.getStatus(), attendance.getArrivedAt(), attendance.getLeftAt(),
				fee == null ? null
						: new TapResponse.Fee(YearMonth.from(fee.getFee().getFeeMonth()), fee.getStatus(),
								FeeServiceImpl.balance(fee)),
				findOverdue(student), told, lock, choices.stream().map(AttendanceServiceImpl::info).toList());
	}

	/** The lock is shown without a class too, so the office can open it before the student comes. */
	private TapResponse withoutClass(TapResult result, Student student, List<ClassSession> choices) {
		return new TapResponse(result, student.getId(), student.getStudentNo(), student.getFullName(), null, null, null,
				null, null, findOverdue(student), false,
				result == TapResult.NO_CLASS ? locks.find(student, null).orElse(null) : null,
				choices.stream().map(AttendanceServiceImpl::info).toList());
	}

	private static SessionInfo info(ClassSession session) {
		return new SessionInfo(session.getId(), session.getTuitionClass().getName(), session.getHall().getName(),
				session.getStartsAt(), session.getEndsAt());
	}

	private BigDecimal findOverdue(Student student) {
		return fees.findOverdue(student.getId(), LocalDates.today(clock)).stream().map(FeeServiceImpl::balance)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private InstituteSetting currentSetting() {
		return settings.findCurrent().orElseGet(InstituteSetting::new);
	}

	@Override
	@Transactional(readOnly = true)
	public AttendanceResponse list(CurrentUser user, long sessionId) {
		ClassSession session = sessions.findById(sessionId)
				.filter(found -> user.role() != Role.TEACHER
						|| found.getTuitionClass().getTeacher().getId() == user.id())
				.orElseThrow(() -> new ResourceNotFoundException("SESSION_NOT_FOUND", "The class date was not found"));
		LocalDate day = session.getStartsAt().toLocalDate();
		Map<Long, Attendance> marked = attendances.findBySession(session).stream()
				.filter(Attendance::counts)
				.collect(Collectors.toMap(each -> each.getStudent().getId(), Function.identity()));
		// Someone who was marked stays in the list, even if their enrolment was ended since.
		Map<Long, Student> all = new HashMap<>();
		enrolments.findStudents(session.getTuitionClass(), day, day).forEach(each -> all.put(each.getId(), each));
		marked.values().forEach(each -> all.put(each.getStudent().getId(), each.getStudent()));
		List<Row> rows = all.values().stream()
				.sorted(Comparator.comparing(Student::getFullName, String.CASE_INSENSITIVE_ORDER)
						.thenComparing(Student::getId))
				.map(student -> toRow(student, marked.get(student.getId()), session)).toList();
		return new AttendanceResponse(session.getTuitionClass().getName(), session.getStartsAt(), session.getEndsAt(),
				rows);
	}

	private static Row toRow(Student student, Attendance attendance, ClassSession session) {
		if (attendance == null) {
			return new Row(student.getId(), student.getStudentNo(), student.getFullName(), null, null, null, false, null);
		}
		LocalDateTime left = attendance.getLeftAt();
		return new Row(student.getId(), student.getStudentNo(), student.getFullName(), attendance.getStatus(),
				attendance.getArrivedAt(), left,
				left != null && left.isBefore(session.getEndsAt().minusMinutes(LEFT_EARLY_MIN)), attendance.getReason());
	}
}
