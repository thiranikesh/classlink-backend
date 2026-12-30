package me.thirannikesh.classlink.service.impl.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.common.Money;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.common.Usernames;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.attendance.Attendance;
import me.thirannikesh.classlink.entity.attendance.AttendanceMethod;
import me.thirannikesh.classlink.entity.attendance.AttendanceStatus;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.audit.AuditLog;
import me.thirannikesh.classlink.entity.chat.ChatMessage;
import me.thirannikesh.classlink.entity.chat.Conversation;
import me.thirannikesh.classlink.entity.classes.AbsenceCheck;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.classes.Enrolment;
import me.thirannikesh.classlink.entity.classes.Hall;
import me.thirannikesh.classlink.entity.classes.Material;
import me.thirannikesh.classlink.entity.classes.MaterialType;
import me.thirannikesh.classlink.entity.classes.Medium;
import me.thirannikesh.classlink.entity.classes.TimetableSlot;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.exam.ExamStatus;
import me.thirannikesh.classlink.entity.fee.FeeRecord;
import me.thirannikesh.classlink.entity.fee.FeeWaiver;
import me.thirannikesh.classlink.entity.fee.Payment;
import me.thirannikesh.classlink.entity.fee.PaymentMethod;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.notification.SmsMessage;
import me.thirannikesh.classlink.entity.notification.SmsStatus;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.onlinetest.TestQuestion;
import me.thirannikesh.classlink.entity.onlinetest.TestStatus;
import me.thirannikesh.classlink.entity.student.Gender;
import me.thirannikesh.classlink.entity.student.Parent;
import me.thirannikesh.classlink.entity.student.Relationship;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.entity.student.StudentCard;
import me.thirannikesh.classlink.entity.student.StudentParent;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.classes.TimetableService;
import me.thirannikesh.classlink.service.impl.classes.ClassTexts;
import me.thirannikesh.classlink.service.notification.SmsText;

/**
 * Invented people and about three months of invented records, up to yesterday. Saved directly, because the services
 * rightly refuse classes, enrolments and attendance in the past.
 * The change history holds only the waived fee, not every invented account and enrolment.
 * The first three students each tell a story: 1 does well, 2 has a late fee, 3 is often absent.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class DemoData {

	private static final int GRADE = 10;
	private static final int LATE_FEE_STUDENT = 1;
	private static final int ABSENT_STUDENT = 2;
	private static final int PART_PAID_STUDENT = 5;
	private static final int WAIVED_STUDENT = 6;
	/** The absent student misses this many of the latest dates of each class. */
	private static final int LAST_MISSED = 3;

	private final EntityManager entities;
	private final JdbcTemplate jdbc;
	private final InstituteRepository institutes;
	private final TimetableService timetable;
	private final Clock clock;

	private record Staff(UserAccount owner, UserAccount office, UserAccount teacher, UserAccount secondTeacher) {
	}

	/** Everything the steps share. */
	private record Demo(Institute institute, String passwordHash, LocalDate from, LocalDate today, Staff staff,
			List<Student> students) {

		Student student(int index) {
			return students.get(index);
		}

		Parent parentOf(int index) {
			return student(index).getParents().get(0).getParent();
		}
	}

	private record Child(String name, Gender gender, int parent) {
	}

	private record Member(Enrolment enrolment, int index) {
	}

	public void fill(Institute institute, String passwordHash) {
		LocalDate today = LocalDates.today(clock);
		LocalDate from = today.withDayOfMonth(1).minusMonths(2);
		InstituteSetting setting = new InstituteSetting();
		setting.setShowRank(true);
		setting.setPaymentSmsEnabled(true);
		setting.setFeeLockEnabled(true);
		entities.persist(setting);
		List.of(new GradeBoundary("A", 75), new GradeBoundary("B", 65), new GradeBoundary("C", 50),
				new GradeBoundary("S", 35), new GradeBoundary("W", 0)).forEach(entities::persist);

		Staff staff = new Staff(
				account(Role.OWNER, "owner@demo.example", "Anura Bandara", "+94700000091", passwordHash),
				account(Role.OFFICE, "office@demo.example", "Kavinda Ranasinghe", "+94700000092", passwordHash),
				account(Role.TEACHER, "teacher@demo.example", "Ishara Gunawardena", "+94700000093", passwordHash),
				account(Role.TEACHER, "teacher2@demo.example", "Malini Dias", "+94700000094", passwordHash));
		Demo demo = new Demo(institute, passwordHash, from, today, staff, new ArrayList<>());
		createStudents(demo);

		Hall hallA = hall("Hall A", 60);
		Hall hallB = hall("Hall B", 30);
		TuitionClass maths = tuitionClass("Maths Grade 10", "Mathematics", staff.teacher(), 2500, 40, from);
		TuitionClass science = tuitionClass("Science Grade 10", "Science", staff.teacher(), 2200, 40, from);
		TuitionClass english = tuitionClass("English Grade 10", "English", staff.secondTeacher(), 1800, 25, from);
		List<Member> inMaths = enrol(demo, maths, List.of(0, 1, 2, 3, 4, 5, 6, 7));
		List<Member> inScience = enrol(demo, science, List.of(0, 1, 2, 3, 4, 5, 6, 7));
		List<Member> inEnglish = enrol(demo, english, List.of(0, 2, 3, 4, 7));
		// There is a class on every day of the week.
		createPastDates(demo, maths, hallA, inMaths, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY);
		createPastDates(demo, science, hallA, inScience, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY);
		createPastDates(demo, english, hallB, inEnglish, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY);
		entities.flush();
		timetable.createMissingForInstitute();

		createFees(demo, List.of(inMaths, inScience, inEnglish));
		createExams(demo, maths, science, english);
		createOnlineTest(maths);
		createMaterials(maths, science);
		createConversations(demo, maths);
		createMessages(demo, maths);
	}

	private UserAccount account(Role role, String username, String fullName, String mobile, String passwordHash) {
		UserAccount user = new UserAccount();
		user.setRole(role);
		user.setUsername(Usernames.normalise(username));
		user.setEmail(role == Role.STUDENT || role == Role.PARENT ? null : username);
		user.setFullName(fullName);
		user.setMobile(mobile);
		user.setPasswordHash(passwordHash);
		entities.persist(user);
		return user;
	}

	private void createStudents(Demo demo) {
		List<Parent> parents = new ArrayList<>();
		for (String name : List.of("Nimal Perera", "Sunethra Fernando", "Chandana Silva", "Priyani Jayasinghe",
				"Rohana Wickramasinghe", "Mohamed Rizwan", "Kumaran Selvam")) {
			Parent parent = new Parent();
			parent.setFullName(name);
			parent.setMobile("+9470000000" + (parents.size() + 1));
			parent.setUser(account(Role.PARENT, parent.getMobile(), name, parent.getMobile(), demo.passwordHash()));
			entities.persist(parent);
			parents.add(parent);
		}
		List<Child> children = List.of(new Child("Kasun Perera", Gender.MALE, 0),
				new Child("Dilini Perera", Gender.FEMALE, 0), new Child("Ruwan Fernando", Gender.MALE, 1),
				new Child("Amaya Silva", Gender.FEMALE, 2), new Child("Tharindu Jayasinghe", Gender.MALE, 3),
				new Child("Nethmi Wickramasinghe", Gender.FEMALE, 4), new Child("Fathima Rizwan", Gender.FEMALE, 5),
				new Child("Arjun Selvam", Gender.MALE, 6));
		for (Child child : children) {
			Parent parent = parents.get(child.parent());
			institutes.takeNextStudentNo(demo.institute().getId());
			String studentNo = "%s-%05d".formatted(demo.institute().getCode().toUpperCase(Locale.ROOT),
					institutes.lastStudentNo(demo.institute().getId()));
			Student student = new Student();
			student.setStudentNo(studentNo);
			student.setFullName(child.name());
			// Children of the same parent are twins, because all are in the same grade.
			student.setDateOfBirth(demo.today().minusYears(15).withDayOfMonth(1).plusDays(child.parent() * 3L));
			student.setGender(child.gender());
			student.setSchool("Example College, Colombo");
			student.setGrade(GRADE);
			student.setAddress((10 + child.parent()) + " Sample Lane, Colombo");
			student.setConsentBy(parent.getFullName());
			student.setConsentAt(LocalDates.instant(demo.from().atTime(9, 0)));
			student.setUser(account(Role.STUDENT, studentNo, child.name(), parent.getMobile(), demo.passwordHash()));
			StudentParent link = new StudentParent(student, parent);
			link.setPrimary(true);
			link.setRelationship(child.parent() % 2 == 0 ? Relationship.FATHER : Relationship.MOTHER);
			student.getParents().add(link);
			entities.persist(student);
			demo.students().add(student);
			entities.persist(new StudentCard(student, "CARD%04d".formatted(demo.students().size())));
		}
	}

	private Hall hall(String name, int capacity) {
		Hall hall = new Hall();
		hall.setName(name);
		hall.setCapacity(capacity);
		entities.persist(hall);
		return hall;
	}

	private TuitionClass tuitionClass(String name, String subject, UserAccount teacher, int fee, int capacity,
			LocalDate from) {
		TuitionClass tuitionClass = new TuitionClass();
		tuitionClass.setName(name);
		tuitionClass.setSubject(subject);
		tuitionClass.setGrade(GRADE);
		tuitionClass.setMedium(Medium.ENGLISH);
		tuitionClass.setTeacher(teacher);
		tuitionClass.setMonthlyFee(BigDecimal.valueOf(fee));
		tuitionClass.setCapacity(capacity);
		tuitionClass.setStartDate(from);
		entities.persist(tuitionClass);
		return tuitionClass;
	}

	private List<Member> enrol(Demo demo, TuitionClass tuitionClass, List<Integer> indexes) {
		return indexes.stream().map(index -> {
			Enrolment enrolment = new Enrolment();
			enrolment.setStudent(demo.student(index));
			enrolment.setTuitionClass(tuitionClass);
			enrolment.setStartDate(demo.from());
			entities.persist(enrolment);
			return new Member(enrolment, index);
		}).toList();
	}

	private void createPastDates(Demo demo, TuitionClass tuitionClass, Hall hall, List<Member> members,
			DayOfWeek... days) {
		List<ClassSession> sessions = new ArrayList<>();
		for (DayOfWeek day : days) {
			TimetableSlot slot = new TimetableSlot();
			slot.setTuitionClass(tuitionClass);
			slot.setHall(hall);
			slot.setDayOfWeek(day.getValue());
			slot.setStartTime(LocalTime.of(15, 30));
			slot.setEndTime(LocalTime.of(17, 30));
			slot.setValidFrom(demo.from());
			entities.persist(slot);
			demo.from().datesUntil(demo.today()).filter(date -> date.getDayOfWeek() == day).forEach(date -> {
				ClassSession session = new ClassSession();
				session.setTuitionClass(tuitionClass);
				session.setSlot(slot);
				session.setHall(hall);
				session.setPlannedDate(date);
				session.setStartsAt(date.atTime(slot.getStartTime()));
				session.setEndsAt(date.atTime(slot.getEndTime()));
				session.setAbsenceCheck(AbsenceCheck.DONE);
				entities.persist(session);
				sessions.add(session);
			});
		}
		sessions.sort((first, second) -> first.getStartsAt().compareTo(second.getStartsAt()));
		for (int number = 0; number < sessions.size(); number++) {
			for (Member member : members) {
				boolean isLast = number >= sessions.size() - LAST_MISSED;
				entities.persist(attendance(demo, sessions.get(number), member, number, isLast));
			}
		}
	}

	/** Always the same pattern, so that every new demo looks alike. */
	private static Attendance attendance(Demo demo, ClassSession session, Member member, int number, boolean isLast) {
		int index = member.index();
		Attendance attendance = new Attendance(session, member.enrolment().getStudent());
		if (index == ABSENT_STUDENT ? isLast || number % 3 == 0 : index > 0 && (number * 3 + index * 5) % 17 == 0) {
			if (index == 3) {
				attendance.miss(AttendanceStatus.EXCUSED, session.getTuitionClass().getTeacher(), "Sick, parent called");
			} else {
				attendance.miss(AttendanceStatus.ABSENT, null, null);
			}
			return attendance;
		}
		boolean late = index > 0 && (number + index) % 11 == 0;
		LocalDateTime arrivedAt = late ? session.getStartsAt().plusMinutes(18)
				: session.getStartsAt().minusMinutes(3 + (number * 7 + index * 4) % 15);
		attendance.arrive(arrivedAt, late ? AttendanceStatus.LATE : AttendanceStatus.PRESENT, AttendanceMethod.CARD,
				demo.staff().office());
		attendance.setLeftAt(session.getEndsAt().plusMinutes(1 + (number + index) % 6));
		return attendance;
	}

	private void createFees(Demo demo, List<List<Member>> classes) {
		YearMonth current = YearMonth.from(demo.today());
		for (YearMonth month = YearMonth.from(demo.from()); !month.isAfter(current); month = month.plusMonths(1)) {
			for (int index = 0; index < demo.students().size(); index++) {
				int studentIndex = index;
				LocalDate feeMonth = month.atDay(1);
				LocalDate dueDate = month.atDay(10);
				List<FeeRecord> fees = classes.stream().flatMap(List::stream)
						.filter(member -> member.index() == studentIndex).map(Member::enrolment)
						.map(enrolment -> new FeeRecord(enrolment, feeMonth, enrolment.getTuitionClass().getMonthlyFee(),
								dueDate))
						.toList();
				fees.forEach(entities::persist);
				pay(demo, index, month, fees);
			}
		}
	}

	private void pay(Demo demo, int index, YearMonth month, List<FeeRecord> fees) {
		boolean isCurrent = month.equals(YearMonth.from(demo.today()));
		if (index == LATE_FEE_STUDENT && !month.atDay(1).equals(demo.from())) {
			return;
		}
		Instant paidAt = earlier(LocalDates.instant(month.atDay(3 + index % 5).atTime(10, 5 * index)));
		PaymentMethod method = index % 3 == 1 ? PaymentMethod.BANK_TRANSFER : PaymentMethod.CASH;
		institutes.takeNextReceiptNo(demo.institute().getId());
		Payment payment = new Payment(demo.student(index), institutes.lastReceiptNo(demo.institute().getId()), method,
				method == PaymentMethod.CASH ? null : "TRF" + month.getMonthValue() + "0" + index,
				demo.staff().office(), UUID.randomUUID().toString());
		if (isCurrent && index == PART_PAID_STUDENT) {
			payment.add(fees.get(0), BigDecimal.valueOf(1000));
		} else if (isCurrent && index == WAIVED_STUDENT) {
			payment.add(fees.get(0), fees.get(0).getAmount());
			waive(demo, fees.get(1), "Help for the family this month");
		} else {
			fees.forEach(fee -> payment.add(fee, fee.getAmount()));
		}
		entities.persist(payment);
		// The entity always saves the present time, and native SQL must name the institute itself.
		jdbc.update("update payment set created_at = ? where id = ? and institute_id = ?", utc(paidAt),
				payment.getId(), demo.institute().getId());
	}

	private void waive(Demo demo, FeeRecord fee, String reason) {
		UserAccount office = demo.staff().office();
		entities.persist(new FeeWaiver(fee, fee.getAmount(), reason, office));
		Student student = fee.getEnrolment().getStudent();
		entities.persist(new AuditLog(office.getId(), office.getFullName(), office.getRole(), AuditAction.FEE_WAIVED,
				"fee_record", fee.getId(), null,
				Map.of("student", student.getStudentNo() + " " + student.getFullName(), "class",
						fee.getEnrolment().getTuitionClass().getName(), "month",
						YearMonth.from(fee.getFeeMonth()).toString(), "amount", Money.format(fee.getAmount())),
				reason));
	}

	/** One mark for each student, in the order in which they were registered. Null means absent. */
	private void createExams(Demo demo, TuitionClass maths, TuitionClass science, TuitionClass english) {
		published(demo, maths, "Algebra test", 49, 82, 64, 71, 58, 77, 45, 69, 88);
		published(demo, maths, "Geometry test", 28, 88, 58, 55, 61, 80, 38, 72, 84);
		published(demo, maths, "Term test", 7, 91, 66, 38, 63, 74, 36, null, 86);
		published(demo, science, "Unit test 1", 42, 79, 70, 62, 66, 81, 52, 74, 68);
		published(demo, science, "Unit test 2", 14, 85, 73, 41, 69, 78, 49, 77, 71);
		exam(english, "Essay writing", demo.today());
	}

	private void published(Demo demo, TuitionClass tuitionClass, String title, int daysAgo, Integer... marks) {
		Exam exam = exam(tuitionClass, title, demo.today().minusDays(daysAgo));
		Instant publishedAt = LocalDates.instant(exam.getExamDate().plusDays(2).atTime(19, 0));
		exam.setMarksSavedAt(publishedAt.minus(Duration.ofMinutes(10)));
		exam.setPublishedAt(publishedAt);
		exam.setStatus(ExamStatus.PUBLISHED);
		for (int index = 0; index < marks.length; index++) {
			ExamMark mark = new ExamMark(exam, demo.student(index));
			mark.setResult(marks[index] == null ? null : BigDecimal.valueOf(marks[index]));
			entities.persist(mark);
		}
	}

	private Exam exam(TuitionClass tuitionClass, String title, LocalDate date) {
		Exam exam = new Exam();
		exam.setTuitionClass(tuitionClass);
		exam.setTitle(title);
		exam.setExamDate(date);
		exam.setTotalMarks(100);
		entities.persist(exam);
		return exam;
	}

	private void createOnlineTest(TuitionClass maths) {
		Instant now = clock.instant();
		OnlineTest test = new OnlineTest();
		test.setTuitionClass(maths);
		test.setTitle("Equations quiz");
		test.setOpensAt(now);
		test.setClosesAt(now.plus(Duration.ofDays(14)));
		test.setMinutes(15);
		test.setStatus(TestStatus.OPENED);
		test.setUpdatedAt(now);
		question(test, "Solve 2x + 6 = 14.", List.of("x = 2", "x = 4", "x = 7", "x = 10"), 1,
				"Take away 6 from both sides to get 2x = 8, then divide by 2.");
		question(test, "What is 3(x + 2) without brackets?", List.of("3x + 2", "x + 6", "3x + 6", "3x + 5"), 2,
				"Multiply both terms inside the brackets by 3.");
		question(test, "Solve x / 5 = 4.", List.of("x = 20", "x = 9", "x = 1", "x = 0.8"), 0,
				"Multiply both sides by 5.");
		question(test, "If y = 2x + 1 and x = 3, what is y?", List.of("5", "6", "8", "7"), 3,
				"Replace x with 3: 2 × 3 + 1 = 7.");
		question(test, "Which value solves x² = 49?", List.of("x = 24.5", "x = 7", "x = 14", "x = 8"), 1,
				"7 × 7 = 49.");
		entities.persist(test);
	}

	private static void question(OnlineTest test, String text, List<String> options, int correct, String explanation) {
		TestQuestion question = new TestQuestion(test, test.getQuestions().size());
		question.setText(text);
		question.setOptions(options);
		question.setCorrectOption(correct);
		question.setMarks(2);
		question.setExplanation(explanation);
		test.getQuestions().add(question);
	}

	private void createMaterials(TuitionClass maths, TuitionClass science) {
		link(maths, "Solving equations", "Algebra", "Watch this before the online test.",
				"https://www.khanacademy.org/math/algebra");
		link(science, "Forces and motion", "Physics", null, "https://www.khanacademy.org/science/physics");
	}

	private void link(TuitionClass tuitionClass, String title, String topic, String description, String link) {
		Material material = new Material();
		material.setTuitionClass(tuitionClass);
		material.setTitle(title);
		material.setTopic(topic);
		material.setDescription(description);
		material.setType(MaterialType.LINK);
		material.setLink(link);
		entities.persist(material);
	}

	private void createConversations(Demo demo, TuitionClass maths) {
		conversation(demo, maths, 0, "Good evening. Is Kasun ready for the term test?",
				"Yes, he is doing very well. Please let him practise geometry a little more.", "Thank you. I will.");
		conversation(demo, maths, ABSENT_STUDENT, "Ruwan missed the last classes. Is he well?",
				"He was ill, but he is better now. He will come to the next class.");
	}

	/** The parent and the teacher write in turn, and the last message is always from the parent. */
	private void conversation(Demo demo, TuitionClass tuitionClass, int index, String... texts) {
		Parent parent = demo.parentOf(index);
		Conversation conversation = new Conversation(tuitionClass, demo.student(index), parent, clock.instant());
		entities.persist(conversation);
		for (int number = 0; number < texts.length; number++) {
			boolean byParent = (texts.length - number) % 2 == 1;
			ChatMessage message = new ChatMessage(conversation,
					byParent ? parent.getUser().getId() : tuitionClass.getTeacher().getId(), texts[number]);
			entities.persist(message);
			conversation.setLastMessage(message.getId(), clock.instant());
		}
	}

	/** Some earlier SMS. They were never sent to anyone, and new ones only reach the server's log. */
	private void createMessages(Demo demo, TuitionClass maths) {
		LocalDate lastMaths = demo.today().minusDays(1);
		while (!List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY).contains(lastMaths.getDayOfWeek())) {
			lastMaths = lastMaths.minusDays(1);
		}
		String month = ClassTexts.month(demo.today(), Language.EN);
		message(demo, 0, SmsEventType.MARKS_PUBLISHED, demo.today().minusDays(5).atTime(19, 0),
				Map.of("exam", "Term test", "class", maths.getName(), "result", "91 out of 100 (A)", "login", ""));
		message(demo, 0, SmsEventType.STUDENT_ARRIVED, lastMaths.atTime(15, 22), Map.of("class", maths.getName(),
				"time", ClassTexts.time(LocalTime.of(15, 22)), "fee", " %s fee: paid.".formatted(month)));
		message(demo, ABSENT_STUDENT, SmsEventType.STUDENT_ABSENT, lastMaths.atTime(16, 1),
				Map.of("class", maths.getName(), "date", ClassTexts.date(lastMaths, Language.EN), "time",
						ClassTexts.time(LocalTime.of(15, 30)), "phone",
						PhoneNumbers.local(demo.institute().getContactPhone())));
		message(demo, 0, SmsEventType.STUDENT_LEFT, lastMaths.atTime(17, 33),
				Map.of("class", maths.getName(), "time", ClassTexts.time(LocalTime.of(17, 33))));
	}

	private void message(Demo demo, int index, SmsEventType type, LocalDateTime time, Map<String, String> values) {
		Map<String, String> all = new HashMap<>(values);
		all.put("institute", demo.institute().getName());
		all.put("student", demo.student(index).getFullName());
		UserAccount user = demo.parentOf(index).getUser();
		Instant sentAt = LocalDates.instant(time);
		SmsMessage message = new SmsMessage();
		message.setEventKey("demo:" + type + ":" + index);
		message.setEventType(type);
		message.setRecipient(user.getMobile());
		message.setUserId(user.getId());
		message.setText(SmsText.fill(type.defaultText(Language.EN), all));
		message.setLanguage(Language.EN);
		message.setParts(SmsText.parts(message.getText()));
		message.setPriority(type.getPriority());
		message.setStatus(SmsStatus.SENT);
		message.setAttempts(1);
		message.setNextAttemptAt(sentAt);
		message.setSentAt(sentAt);
		entities.persist(message);
		jdbc.update("update sms_message set created_at = ? where id = ? and institute_id = ?", utc(sentAt),
				message.getId(), demo.institute().getId());
	}

	private Instant earlier(Instant time) {
		Instant now = clock.instant();
		return time.isBefore(now) ? time : now;
	}

	/** Hibernate stores times in UTC, whatever the server's own time zone is. */
	private static LocalDateTime utc(Instant time) {
		return LocalDateTime.ofInstant(time, ZoneOffset.UTC);
	}
}
