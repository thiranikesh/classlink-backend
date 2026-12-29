package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Exams, marks, publishing and results (EXM-1 to EXM-9). */
class ExamTests extends ClassTestBase {

	@Autowired
	private InstituteSettingRepository settings;
	@Autowired
	private GradeBoundaryRepository grades;

	private String teacherToken;
	private long maths;
	private long exam;
	private String mother;
	private long amara;
	private long bimal;
	private long chathura;
	private long dilini;

	@Override
	void use(Institute chosen) throws Exception {
		super.use(chosen);
		TenantContext.runAs(chosen.getId(), () -> {
			settings.save(new InstituteSetting());
			grades.saveAll(List.of(new GradeBoundary("A", 75), new GradeBoundary("B", 65), new GradeBoundary("C", 50),
					new GradeBoundary("S", 35), new GradeBoundary("W", 0)));
		});
		teacherToken = tokenOf(chosen, teacher);
		maths = newClass("Maths 10", teacher, 30);
	}

	@BeforeEach
	void createExam() throws Exception {
		mother = randomMobile();
		amara = enrolled("Amara", mother);
		bimal = enrolled("Bimal", randomMobile());
		chathura = enrolled("Chathura", randomMobile());
		dilini = enrolled("Dilini", mother);
		exam = newExam(teacherToken, maths, "Term test", TODAY, 100);
	}

	@Test
	void marksGetGradesAndSharedRanks() throws Exception {
		save(0, mark(amara, "90"), mark(bimal, "80"), mark(chathura, "80.00"), mark(dilini, "74.99"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.exam.version").value(1))
				.andExpect(jsonPath("$.students[*].fullName", contains("Amara", "Bimal", "Chathura", "Dilini")))
				.andExpect(jsonPath("$.students[*].rank", contains(1, 2, 2, 4)))
				.andExpect(jsonPath("$.students[*].grade", contains("A", "A", "A", "B")))
				.andExpect(jsonPath("$.average").value(81.2)).andExpect(jsonPath("$.lowest").value(74.99));
		// Dilini becomes absent, so she has no rank. Bimal becomes unmarked again.
		save(1, "{\"studentId\": %d, \"marks\": null, \"absent\": true}".formatted(dilini),
				"{\"studentId\": %d, \"marks\": null, \"absent\": false}".formatted(bimal))
				.andExpect(jsonPath("$.students[3].absent").value(true)).andExpect(jsonPath("$.students[3].rank").isEmpty())
				.andExpect(jsonPath("$.students[1].marks").isEmpty()).andExpect(jsonPath("$.students[2].rank").value(2));
	}

	@Test
	void marksAreChecked() throws Exception {
		for (String wrong : new String[] { "-1", "100.01" }) {
			save(0, mark(amara, wrong)).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("MARK_OUT_OF_RANGE"));
		}
		save(0, mark(amara, "50.555")).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		long outsider = newStudent("Outsider");
		save(0, mark(outsider, "50")).andExpect(status().isNotFound());
		save(0, mark(amara, "80")).andExpect(status().isOk());
		save(0, mark(amara, "10")).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
		change(patch("/api/v1/exams/" + exam), body(1, "Term test", TODAY, 70)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("TOTAL_TOO_LOW"));
		change(patch("/api/v1/exams/" + exam), body(1, "Term test", TODAY, 90).replace("\"version\": 1", "\"version\": null"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECORD_CHANGED"));

		long later = newExam(teacherToken, maths, "Next week", TODAY.plusDays(7), 50);
		change(put("/api/v1/exams/" + later + "/marks"), marks(0, mark(amara, "5"))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EXAM_NOT_HELD"));
	}

	@Test
	void publishingNeedsEveryMarkAndTellsParentsOnce() throws Exception {
		save(0, mark(amara, "90"), mark(bimal, "80"), mark(chathura, "40.5"));
		publish(1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MARKS_MISSING"));
		save(1, "{\"studentId\": %d, \"marks\": null, \"absent\": true}".formatted(dilini)).andExpect(status().isOk());
		results(studentToken(amara), null).andExpect(jsonPath("$.items.length()").value(0));

		change(post("/api/v1/exams/" + exam + "/publish/preview"), "{\"version\": 2}").andExpect(status().isOk())
				.andExpect(jsonPath("$.messages").value(4)).andExpect(jsonPath("$.text", containsString(loginLink())));
		assertThat(messages("MARKS_PUBLISHED")).isZero();
		publish(2).andExpect(status().isOk()).andExpect(jsonPath("$.exam.status").value("PUBLISHED"));
		assertThat(messages("MARKS_PUBLISHED")).isEqualTo(4);
		// The mother has two children in the class, and hears about each of them.
		assertThat(jdbc.queryForList("select text from sms_message where recipient = ? and event_type = 'MARKS_PUBLISHED' "
				+ "order by text", String.class, mother)).containsExactly(
						"Test Institute: marks of Amara for Term test, Maths 10: 90/100 (A) Log in: " + loginLink(),
						"Test Institute: marks of Dilini for Term test, Maths 10: Absent Log in: " + loginLink());
		// The messages are still waiting, so a correction changes them instead of sending the old marks first.
		correct(teacherToken, amara, 3, "91.5", "One more mark", true).andExpect(status().isOk());
		assertThat(messages("MARKS_CORRECTED")).isZero();
		assertThat(count("sms_message where recipient = ? and text like ?", mother,
				"%Amara%: 91.5/100 (A) Log in: " + loginLink())).isEqualTo(1);

		publish(4).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EXAM_PUBLISHED"));
		save(4, mark(amara, "10")).andExpect(jsonPath("$.code").value("EXAM_PUBLISHED"));
		mvc.perform(as(teacherToken, delete("/api/v1/exams/" + exam))).andExpect(status().isConflict());
	}

	@Test
	void theLoginLinkIsInTheParentsLanguageAndOnlyForThoseWithALogin() throws Exception {
		jdbc.update("update user_account set language = 'SI' where mobile = ? and role = 'PARENT'", mother);
		jdbc.update("update parent set user_id = null where institute_id = ? and mobile <> ?", institute.getId(), mother);
		saveAllAndPublish();
		// Other tests share this database and expect every parent to have a login.
		jdbc.update("update parent p join user_account u on u.institute_id = p.institute_id and u.username = p.mobile "
				+ "and u.role = 'PARENT' set p.user_id = u.id where p.user_id is null");
		assertThat(count("sms_message where recipient = ? and text like ?", mother, "%(A) පිවිසෙන්න: " + loginLink())).isEqualTo(1);
		assertThat(messages("MARKS_PUBLISHED")).isEqualTo(4);
		assertThat(count("sms_message where institute_id = ? and event_type = 'MARKS_PUBLISHED' and recipient <> ? "
				+ "and text like '%http%'", institute.getId(), mother)).isZero();
	}

	@Test
	void studentsSeeTheirOwnMarksAndTheFirstThreePlacesOnly() throws Exception {
		saveAllAndPublish();
		String fourth = studentToken(dilini);
		// Ranks are off for a new institute.
		results(fourth, null).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].marks").value(20.0))
				.andExpect(jsonPath("$.items[0].grade").value("W")).andExpect(jsonPath("$.items[0].average").value(60.0))
				.andExpect(jsonPath("$.items[0].rank").isEmpty()).andExpect(jsonPath("$.items[0].topThree.length()").value(0))
				.andExpect(content().string(not(containsString("Amara"))));

		showRank();
		results(fourth, null).andExpect(jsonPath("$.items[0].rank").value(4)).andExpect(jsonPath("$.items[0].ranked").value(4))
				.andExpect(jsonPath("$.items[0].topThree[*].name", contains("Amara", "Bimal", "Chathura")))
				.andExpect(jsonPath("$.items[0].topThree[*].marks", contains(90.0, 80.0, 50.0)));
		results(studentToken(amara), null).andExpect(jsonPath("$.items[0].topThree[0].own").value(true))
				.andExpect(jsonPath("$.items[0].topThree[1].own").value(false))
				// Knowing the other three, she could calculate Dilini's marks from the average.
				.andExpect(jsonPath("$.items[0].average").isEmpty())
				.andExpect(content().string(not(containsString("Dilini"))));
	}

	@Test
	void theAverageIsHiddenWhenItWouldGiveAwayAnotherMark() throws Exception {
		save(0, mark(amara, "90"), mark(bimal, "80"), absent(chathura), absent(dilini)).andExpect(status().isOk());
		publish(1).andExpect(status().isOk());
		results(studentToken(amara), null).andExpect(jsonPath("$.items[0].marks").value(90.0))
				.andExpect(jsonPath("$.items[0].average").isEmpty());

		// Amara and Dilini share a mother, who knows two of these three marks.
		exam = newExam(teacherToken, maths, "Second", TODAY, 100);
		save(0, mark(amara, "90"), mark(bimal, "80"), absent(chathura), mark(dilini, "20")).andExpect(status().isOk());
		publish(1).andExpect(status().isOk());
		results(motherToken(), amara).andExpect(jsonPath("$.items[0].average").isEmpty());
		results(studentToken(amara), null).andExpect(jsonPath("$.items[0].average").value(63.3));
	}

	@Test
	void savingTwiceAtOnceKeepsOnlyOne() throws Exception {
		String[] bodies = { marks(0, mark(amara, "90"), mark(bimal, "80")), marks(0, mark(chathura, "50"), mark(dilini, "20")) };
		var answers = Stream.of(bodies).map(body -> CompletableFuture.supplyAsync(() -> {
			try {
				return change(put("/api/v1/exams/" + exam + "/marks"), body).andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		})).toList();
		assertThat(answers.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(200, 409);
	}

	@Test
	void parentsSeeOnlyTheirOwnChildren() throws Exception {
		saveAllAndPublish();
		String parent = motherToken();
		results(parent, amara).andExpect(jsonPath("$.items[0].marks").value(90.0));
		results(parent, dilini).andExpect(jsonPath("$.items[0].marks").value(20.0));
		results(parent, bimal).andExpect(status().isNotFound());
		results(parent, null).andExpect(status().isNotFound());
		// A student cannot ask for someone else either. The number is ignored.
		results(studentToken(amara), bimal).andExpect(jsonPath("$.items[0].marks").value(90.0));
	}

	@Test
	void correctingAPublishedMarkIsRecorded() throws Exception {
		saveAllAndPublish();
		jdbc.update("update sms_message set status = 'SENT' where institute_id = ?", institute.getId());
		correct(teacherToken, dilini, 2, "85", " ", true).andExpect(status().isBadRequest());
		correct(teacherToken, dilini, 2, "20", "Again", true).andExpect(jsonPath("$.code").value("MARK_UNCHANGED"));
		correct(teacherToken, dilini, 2, "85", "Added wrongly", true).andExpect(status().isOk())
				.andExpect(jsonPath("$.students[3].grade").value("A")).andExpect(jsonPath("$.students[3].rank").value(2))
				.andExpect(jsonPath("$.students[1].rank").value(3));
		correct(teacherToken, dilini, 2, "60", "Old screen", true).andExpect(status().isConflict());
		assertThat(messages("MARKS_CORRECTED")).isEqualTo(1);
		correct(teacherToken, bimal, 3, "81", "One more mark", false).andExpect(status().isOk());
		assertThat(messages("MARKS_CORRECTED")).isEqualTo(1);
		assertThat(count("audit_log where institute_id = ? and action = 'PUBLISHED_MARK_CHANGED' "
				+ "and reason = 'Added wrongly' and old_values like '%\"20\"%' and new_values like '%\"85\"%'", institute.getId())).isEqualTo(1);
	}

	@Test
	void onlyTheClassTeacherChangesMarks() throws Exception {
		saveAllAndPublish();
		long draft = newExam(teacherToken, maths, "Quiz", TODAY, 10);
		String otherTeacher = tokenFor(institute, Role.TEACHER);
		String owner = tokenFor(institute, Role.OWNER);
		for (String token : new String[] { owner, office }) {
			mvc.perform(as(token, get("/api/v1/exams/" + exam))).andExpect(status().isOk());
			mvc.perform(as(token, get("/api/v1/classes/" + maths + "/exams"))).andExpect(jsonPath("$.items.length()").value(2));
			refuseChanges(token, draft, 403);
			correct(token, amara, 2, "10", "No", false).andExpect(status().isForbidden());
		}
		for (String token : new String[] { studentToken(amara), tokenFor(institute, Role.PARENT) }) {
			mvc.perform(as(token, get("/api/v1/exams/" + exam))).andExpect(status().isForbidden());
			mvc.perform(as(token, get("/api/v1/classes/" + maths + "/exams"))).andExpect(status().isForbidden());
			studentInClass(token, amara).andExpect(status().isForbidden());
			refuseChanges(token, draft, 403);
			correct(token, amara, 2, "100", "Mine", false).andExpect(status().isForbidden());
		}
		mvc.perform(as(otherTeacher, get("/api/v1/exams/" + exam))).andExpect(status().isNotFound());
		studentInClass(otherTeacher, amara).andExpect(status().isNotFound());
		refuseChanges(otherTeacher, draft, 404);
		correct(otherTeacher, amara, 2, "10", "No", false).andExpect(status().isNotFound());
		results(teacherToken, amara).andExpect(status().isForbidden());

		studentInClass(teacherToken, amara).andExpect(jsonPath("$.items[0].rank").value(1));
		mvc.perform(as(teacherToken, delete("/api/v1/exams/" + draft))).andExpect(status().isNoContent());
	}

	@Test
	void anotherInstituteCannotReachExams() throws Exception {
		saveAllAndPublish();
		long draft = newExam(teacherToken, maths, "Quiz", TODAY, 10);
		String first = teacherToken;
		long firstClass = maths;
		use(newInstitute());
		for (String token : new String[] { teacherToken, tokenFor(institute, Role.OWNER) }) {
			mvc.perform(as(token, get("/api/v1/exams/" + exam))).andExpect(status().isNotFound());
			mvc.perform(as(token, get("/api/v1/classes/" + firstClass + "/exams"))).andExpect(status().isNotFound());
			mvc.perform(as(token, get("/api/v1/classes/" + firstClass + "/students/" + amara + "/results")))
					.andExpect(status().isNotFound());
			// Their own class with a student of the first institute.
			studentInClass(token, amara).andExpect(jsonPath("$.items.length()").value(0));
		}
		long theirs = maths;
		maths = firstClass;
		refuseChanges(teacherToken, draft, 404);
		correct(teacherToken, amara, 2, "10", "No", false).andExpect(status().isNotFound());
		long own = newExam(teacherToken, theirs, "Own", TODAY, 100);
		change(put("/api/v1/exams/" + own + "/marks"), marks(0, mark(amara, "5"))).andExpect(status().isNotFound());
		mvc.perform(as(first, get("/api/v1/exams/" + exam))).andExpect(jsonPath("$.students[0].marks").value(90.0));
	}

	@Test
	void whoSitsAnExamDependsOnItsDay() throws Exception {
		jdbc.update("update enrolment set start_date = ?, end_date = ? where student_id = ?", TODAY.minusDays(9),
				TODAY.minusDays(2), dilini);
		mvc.perform(as(teacherToken, get("/api/v1/exams/" + exam))).andExpect(jsonPath("$.students.length()").value(3));
		long earlier = newExam(teacherToken, maths, "Earlier", TODAY.minusDays(3), 100);
		mvc.perform(as(teacherToken, get("/api/v1/exams/" + earlier)))
				.andExpect(jsonPath("$.students[*].fullName", contains("Dilini")));
	}

	private String loginLink() {
		return "http://" + institute.getCode() + ".localhost:5173/login";
	}

	private void saveAllAndPublish() throws Exception {
		save(0, mark(amara, "90"), mark(bimal, "80"), mark(chathura, "50"), mark(dilini, "20")).andExpect(status().isOk());
		publish(1).andExpect(status().isOk());
	}

	private void refuseChanges(String token, long draft, int expected) throws Exception {
		mvc.perform(json(as(token, post("/api/v1/classes/" + maths + "/exams")), body(0, "Mine", TODAY, 10)))
				.andExpect(status().is(expected));
		mvc.perform(json(as(token, patch("/api/v1/exams/" + draft)), body(0, "Mine", TODAY, 10))).andExpect(status().is(expected));
		mvc.perform(json(as(token, put("/api/v1/exams/" + draft + "/marks")), marks(0, mark(amara, "5"))))
				.andExpect(status().is(expected));
		mvc.perform(json(as(token, post("/api/v1/exams/" + draft + "/publish")), "{\"version\": 0}")).andExpect(status().is(expected));
		mvc.perform(json(as(token, post("/api/v1/exams/" + draft + "/publish/preview")), "{\"version\": 0}"))
				.andExpect(status().is(expected));
		mvc.perform(as(token, delete("/api/v1/exams/" + draft))).andExpect(status().is(expected));
	}

	private void showRank() {
		jdbc.update("update institute_setting set show_rank = true where institute_id = ?", institute.getId());
	}

	private long enrolled(String name, String parentMobile) throws Exception {
		long student = id(send("/students", """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": null, "consentGiven": true, "allowDuplicate": true, "language": "EN", "parents": [
				 {"fullName": "Parent", "mobile": "%s", "relationship": "MOTHER", "primary": true, "language": "EN"}]}"""
				.formatted(name, parentMobile)));
		enrol(maths, student, false).andExpect(status().isCreated());
		return student;
	}

	private String studentToken(long studentId) {
		return tokenOf(institute, jdbc.queryForObject("select user_id from student where id = ?", Long.class, studentId));
	}

	private String motherToken() {
		return tokenOf(institute, jdbc.queryForObject(
				"select user_id from parent where institute_id = ? and mobile = ?", Long.class, institute.getId(), mother));
	}

	private long newExam(String token, long classId, String title, LocalDate date, int total) throws Exception {
		return id(mvc.perform(json(as(token, post("/api/v1/classes/" + classId + "/exams")), body(0, title, date, total))));
	}

	private ResultActions change(MockHttpServletRequestBuilder request,
			String body) throws Exception {
		return mvc.perform(json(as(teacherToken, request), body));
	}

	private ResultActions save(int version, String... entries) throws Exception {
		return change(put("/api/v1/exams/" + exam + "/marks"), marks(version, entries));
	}

	private ResultActions publish(int version) throws Exception {
		return change(post("/api/v1/exams/" + exam + "/publish"), "{\"version\": %d}".formatted(version));
	}

	private ResultActions correct(String token, long student, int version, String value, String reason, boolean sms)
			throws Exception {
		return mvc.perform(json(as(token, patch("/api/v1/exams/" + exam + "/marks/" + student)),
				"{\"version\": %d, \"marks\": %s, \"absent\": false, \"reason\": \"%s\", \"sendSms\": %b}"
						.formatted(version, value, reason, sms)));
	}

	private ResultActions results(String token, Long student) throws Exception {
		return mvc.perform(as(token, get("/api/v1/me/results" + (student == null ? "" : "?studentId=" + student))));
	}

	private ResultActions studentInClass(String token, long student) throws Exception {
		return mvc.perform(as(token, get("/api/v1/classes/" + maths + "/students/" + student + "/results")));
	}

	private int messages(String type) {
		return count("sms_message where institute_id = ? and event_type = ?", institute.getId(), type);
	}

	private static String body(int version, String title, LocalDate date, int total) {
		return "{\"version\": %d, \"title\": \"%s\", \"examDate\": \"%s\", \"totalMarks\": %d}".formatted(version, title,
				date, total);
	}

	private static String marks(int version, String... entries) {
		return "{\"version\": %d, \"marks\": [%s]}".formatted(version, String.join(",", entries));
	}

	private static String mark(long student, String marks) {
		return "{\"studentId\": %d, \"marks\": %s, \"absent\": false}".formatted(student, marks);
	}

	private static String absent(long student) {
		return "{\"studentId\": %d, \"marks\": null, \"absent\": true}".formatted(student);
	}
}
