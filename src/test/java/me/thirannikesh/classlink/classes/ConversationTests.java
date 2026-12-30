package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;

/** Messages between parents and teachers. */
class ConversationTests extends ClassTestBase {

	private String mobile;
	private String teacherToken;
	private String mother;
	private long maths;
	private long amara;

	@Override
	void use(Institute chosen) throws Exception {
		super.use(chosen);
		teacherToken = tokenOf(chosen, teacher);
		maths = newClass("Maths 10", teacher, 30);
		mobile = randomMobile();
		amara = child("Amara", mobile);
		enrol(maths, amara, false).andExpect(status().isCreated());
		mother = parentToken(mobile);
	}

	@Test
	void aParentAndTheTeacherTalk() throws Exception {
		contacts(mother, "").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].studentName").value("Amara"))
				.andExpect(jsonPath("$[0].conversationId").isEmpty());
		long id = start(mother, maths, amara, null, "  Hello  ");
		contacts(mother, "").andExpect(jsonPath("$[0].conversationId").value(id));
		unread(teacherToken, 1);
		unread(mother, 0);
		list(teacherToken).andExpect(jsonPath("$.items[0].lastText").value("Hello")).andExpect(jsonPath("$.items[0].unread").value(1));

		send(teacherToken, id, "Good morning").andExpect(status().isCreated());
		messages(mother, id).andExpect(jsonPath("$.messages[*].text", contains("Hello", "Good morning")))
				.andExpect(jsonPath("$.messages[*].fromTeacher", contains(false, true)))
				.andExpect(jsonPath("$.canWrite").value(true)).andExpect(jsonPath("$.teacherReadId").value(0));
		long first = message(teacherToken, id, 0);
		markRead(teacherToken, id, first).andExpect(status().isNoContent());
		unread(teacherToken, 0);
		messages(mother, id).andExpect(jsonPath("$.teacherReadId").value(first));
		// Writing the first message again continues the same conversation.
		assertThat(start(mother, maths, amara, null, "Again")).isEqualTo(id);
		// Phone numbers never leave the server here.
		String digits = mobile.substring(mobile.length() - 9);
		messages(teacherToken, id).andExpect(content().string(not(containsString(digits))));
		contacts(teacherToken, "?classId=" + maths + "&studentId=" + amara).andExpect(jsonPath("$[0].parentJoined").value(false))
				.andExpect(content().string(not(containsString(digits))));
	}

	@Test
	void readingNeverGoesBackOrPastTheConversation() throws Exception {
		long id = start(mother, maths, amara, null, "One");
		send(mother, id, "Two").andExpect(status().isCreated());
		long one = message(teacherToken, id, 0);
		long two = message(teacherToken, id, 1);
		markRead(teacherToken, id, two + 1000);
		messages(mother, id).andExpect(jsonPath("$.teacherReadId").value(two));
		markRead(teacherToken, id, one);
		messages(mother, id).andExpect(jsonPath("$.teacherReadId").value(two));
		send(mother, id, "Three").andExpect(status().isCreated());
		unread(teacherToken, 1);
	}

	@Test
	void aTeacherChoosesWhichParentToWriteTo() throws Exception {
		String fatherMobile = randomMobile();
		long both = childOf("Both", fatherMobile, mobile);
		enrol(maths, both, false).andExpect(status().isCreated());
		ResultActions found = contacts(teacherToken, "?classId=" + maths + "&studentId=" + both).andExpect(jsonPath("$.length()").value(2));
		long father = parentId(fatherMobile);
		long id = start(teacherToken, maths, both, father, "For the father");
		found.andExpect(status().isOk());
		messages(parentToken(fatherMobile), id).andExpect(status().isOk());
		// The other parent has their own conversations.
		messages(mother, id).andExpect(status().isNotFound());
		unread(mother, 0);
		contacts(teacherToken, "").andExpect(jsonPath("$", empty()));
		first(teacherToken, maths, both, null).andExpect(status().isNotFound());
		// A parent cannot write as someone else.
		long own = start(mother, maths, both, father, "As myself");
		list(mother).andExpect(jsonPath("$.items[0].id").value(own));
	}

	@Test
	void nobodyWritesAfterTheStudentLeavesOrTheTeacherChanges() throws Exception {
		long id = start(mother, maths, amara, null, "Hello");
		jdbc.update("update enrolment set start_date = date_sub(start_date, interval 9 day), end_date = curdate() - interval 1 day where student_id = ?", amara);
		for (String token : new String[] { mother, teacherToken }) {
			send(token, id, "More").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONVERSATION_CLOSED"));
			messages(token, id).andExpect(jsonPath("$.canWrite").value(false)).andExpect(jsonPath("$.messages.length()").value(1));
		}
		contacts(mother, "").andExpect(jsonPath("$", empty()));
		first(mother, maths, amara, null).andExpect(status().isNotFound());

		jdbc.update("update enrolment set end_date = null where student_id = ?", amara);
		send(mother, id, "Back").andExpect(status().isCreated());
		long next = newTeacher();
		jdbc.update("update class set teacher_id = ? where id = ?", next, maths);
		send(mother, id, "Old teacher").andExpect(status().isConflict());
		send(teacherToken, id, "Old teacher").andExpect(status().isConflict());
		// The new teacher gets a new conversation and cannot read the old one.
		assertThat(start(mother, maths, amara, null, "New teacher")).isNotEqualTo(id);
		messages(tokenOf(institute, next), id).andExpect(status().isNotFound());
		messages(teacherToken, id).andExpect(status().isOk());
	}

	@Test
	void theOwnerMayReadAndItIsRecorded() throws Exception {
		long id = start(mother, maths, amara, null, "Private words");
		String owner = tokenFor(institute, Role.OWNER);
		list(owner).andExpect(jsonPath("$.items[0].id").value(id)).andExpect(content().string(not(containsString("Private words"))));
		assertThat(reads()).isZero();
		messages(owner, id).andExpect(jsonPath("$.messages[0].text").value("Private words")).andExpect(jsonPath("$.canWrite").value(false));
		assertThat(reads()).isEqualTo(1);
		mvc.perform(as(owner, get("/api/v1/audit-log?action=CONVERSATION_READ"))).andExpect(jsonPath("$.items[0].newValues.student", containsString("Amara")))
				.andExpect(content().string(not(containsString("Private words"))));
		send(owner, id, "Hi").andExpect(status().isForbidden());
		markRead(owner, id, 1).andExpect(status().isForbidden());
		first(owner, maths, amara, null).andExpect(status().isForbidden());
		contacts(owner, "").andExpect(status().isForbidden());
		mvc.perform(as(owner, get("/api/v1/conversations/unread"))).andExpect(status().isForbidden());
		messages(teacherToken, id).andExpect(status().isOk());
		assertThat(reads()).isEqualTo(1);
		mvc.perform(as(owner, get("/api/v1/conversations/" + id + "/messages?before=1"))).andExpect(status().isOk());
		assertThat(reads()).isEqualTo(2);
	}

	@Test
	void aParentWhoIsReplacedKeepsTheirMessagesToThemselves() throws Exception {
		long id = start(mother, maths, amara, null, "Private words");
		long motherId = parentId(mobile);
		String fatherMobile = randomMobile();
		mvc.perform(json(as(office, patch("/api/v1/students/" + amara)), """
				{"version": 0, "fullName": "Amara", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": null, "status": "ACTIVE", "parents": [
				 {"id": %d, "fullName": "Someone Else", "mobile": "%s", "relationship": "FATHER", "primary": true}]}"""
				.formatted(motherId, fatherMobile))).andExpect(status().isOk());
		assertThat(parentId(fatherMobile)).isNotEqualTo(motherId);
		String father = parentToken(fatherMobile);
		messages(father, id).andExpect(status().isNotFound());
		list(father).andExpect(jsonPath("$.items", empty()));
		send(teacherToken, id, "Still there?").andExpect(status().isConflict());
		assertThat(start(father, maths, amara, null, "I am new")).isNotEqualTo(id);
	}

	@Test
	void onlyActiveStudentsAndRealTeachersCanBeWrittenAbout() throws Exception {
		long id = start(mother, maths, amara, null, "Hello");
		for (String[] change : new String[][] { { "student set status = 'INACTIVE' where id = " + amara, "student set status = 'ACTIVE' where id = " + amara },
				{ "user_account set role = 'OFFICE' where id = " + teacher, "user_account set role = 'TEACHER' where id = " + teacher },
				{ "enrolment set start_date = date_add(start_date, interval 9 day) where student_id = " + amara, "enrolment set start_date = date_sub(start_date, interval 9 day) where student_id = " + amara } }) {
			jdbc.update("update " + change[0]);
			contacts(mother, "").andExpect(jsonPath("$", empty()));
			send(mother, id, "Hi").andExpect(status().isConflict());
			first(mother, maths, amara, null).andExpect(status().isNotFound());
			jdbc.update("update " + change[1]);
		}
		send(mother, id, "Hi").andExpect(status().isCreated());
	}

	@Test
	void searchingFindsOnlyWhatTheUserMaySee() throws Exception {
		long id = start(mother, maths, amara, null, "Hello");
		String otherMobile = randomMobile();
		long bimal = child("Bimal", otherMobile);
		long science = newClass("Science", newTeacher(), 30);
		enrol(science, bimal, false).andExpect(status().isCreated());
		long other = start(parentToken(otherMobile), science, bimal, null, "Hello");
		String owner = tokenFor(institute, Role.OWNER);
		// Every class and parent name matches one of these.
		for (String text : new String[] { "Parent", "a" }) {
			search(mother, text).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(id));
			search(teacherToken, text).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(id));
			search(owner, text).andExpect(jsonPath("$.items[*].id", contains((int) other, (int) id)));
		}
		search(owner, "Amara").andExpect(jsonPath("$.items[*].id", contains((int) id)));
		search(mother, "Bimal").andExpect(jsonPath("$.items", empty()));
		use(newInstitute());
		start(mother, maths, amara, null, "Hello");
		search(tokenFor(institute, Role.OWNER), "Parent").andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void othersCannotReadOrWrite() throws Exception {
		long id = start(mother, maths, amara, null, "Hello");
		for (Role role : new Role[] { Role.OFFICE, Role.STUDENT }) {
			String token = tokenFor(institute, role);
			for (ResultActions refused : new ResultActions[] { list(token), messages(token, id), send(token, id, "Hi"), contacts(token, ""),
					first(token, maths, amara, null), markRead(token, id, 1), mvc.perform(as(token, get("/api/v1/conversations/unread"))) }) {
				refused.andExpect(status().isForbidden());
			}
		}
		String otherMobile = randomMobile();
		child("Stranger", otherMobile);
		for (String token : new String[] { tokenFor(institute, Role.TEACHER), parentToken(otherMobile) }) {
			refuse(token, id);
		}
		long oldClass = maths;
		long oldStudent = amara;
		use(newInstitute());
		refuse(mother, id);
		refuse(teacherToken, id);
		messages(tokenFor(institute, Role.OWNER), id).andExpect(status().isNotFound());
		first(mother, oldClass, oldStudent, null).andExpect(status().isNotFound());
	}

	private void refuse(String token, long id) throws Exception {
		messages(token, id).andExpect(status().isNotFound());
		send(token, id, "Hi").andExpect(status().isNotFound());
		markRead(token, id, 1).andExpect(status().isNotFound());
		list(token).andExpect(jsonPath("$.items", empty()));
	}

	@Test
	void textIsCheckedAndLimited() throws Exception {
		long id = start(mother, maths, amara, null, "Hello");
		send(mother, id, "  ").andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		send(mother, id, "a".repeat(1001)).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		for (int i = 0; i < 19; i++) {
			send(mother, id, "Message " + i).andExpect(status().isCreated());
		}
		send(mother, id, "Too much").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("MESSAGE_LIMIT"));
		send(teacherToken, id, "Calm down").andExpect(status().isCreated());
	}

	@Test
	void olderMessagesAreLoadedInParts() throws Exception {
		long id = start(mother, maths, amara, null, "1");
		for (int i = 2; i <= 55; i++) {
			jdbc.update("insert into chat_message (institute_id, conversation_id, sender_id, text, created_at) values (?, ?, ?, ?, utc_timestamp())",
					institute.getId(), id, teacher, String.valueOf(i));
		}
		ResultActions newest = messages(mother, id).andExpect(jsonPath("$.hasEarlier").value(true)).andExpect(jsonPath("$.messages.length()").value(50))
				.andExpect(jsonPath("$.messages[0].text").value("6")).andExpect(jsonPath("$.messages[49].text").value("55"));
		mvc.perform(as(mother, get("/api/v1/conversations/" + id + "/messages?before=" + read(newest, "$.messages[0].id"))))
				.andExpect(jsonPath("$.hasEarlier").value(false)).andExpect(jsonPath("$.messages[*].text", contains("1", "2", "3", "4", "5")));
	}

	@Test
	void twoFirstMessagesAtOnceMakeOneConversation() throws Exception {
		List<Integer> results = IntStream.range(0, 4).parallel().mapToObj(i -> {
			try {
				return first(i % 2 == 0 ? mother : teacherToken, maths, amara, parentId(mobile)).andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(results).containsOnly(201);
		assertThat(count("conversation where institute_id = ?", institute.getId())).isEqualTo(1);
		assertThat(count("chat_message where institute_id = ?", institute.getId())).isEqualTo(4);
	}

	private long child(String name, String parentMobile) throws Exception {
		return childOf(name, parentMobile);
	}

	private long childOf(String name, String... mobiles) throws Exception {
		StringBuilder list = new StringBuilder();
		for (int i = 0; i < mobiles.length; i++) {
			list.append(i == 0 ? "" : ",").append("{\"fullName\": \"Parent\", \"mobile\": \"%s\", \"relationship\": \"GUARDIAN\", \"primary\": %b}"
					.formatted(mobiles[i], i == 0));
		}
		return id(send("/students", """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": null, "consentGiven": true, "allowDuplicate": true, "language": "EN", "parents": [%s]}"""
				.formatted(name, list)));
	}

	private long parentId(String parentMobile) {
		return jdbc.queryForObject("select id from parent where institute_id = ? and mobile like ?", Long.class, institute.getId(),
				"%" + parentMobile.substring(parentMobile.length() - 9));
	}

	private String parentToken(String parentMobile) {
		return tokenOf(institute, jdbc.queryForObject("select user_id from parent where id = ?", Long.class, parentId(parentMobile)));
	}

	private int reads() {
		return count("audit_log where action = 'CONVERSATION_READ' and institute_id = ?", institute.getId());
	}

	private ResultActions contacts(String token, String query) throws Exception {
		return mvc.perform(as(token, get("/api/v1/conversations/contacts" + query)));
	}

	private ResultActions list(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/conversations")));
	}

	private ResultActions search(String token, String text) throws Exception {
		return mvc.perform(as(token, get("/api/v1/conversations").param("search", text)));
	}

	private ResultActions messages(String token, long id) throws Exception {
		return mvc.perform(as(token, get("/api/v1/conversations/" + id + "/messages")));
	}

	private long message(String token, long id, int place) throws Exception {
		return ((Number) JsonPath.read(messages(token, id).andReturn().getResponse().getContentAsString(), "$.messages[" + place + "].id")).longValue();
	}

	private void unread(String token, int expected) throws Exception {
		mvc.perform(as(token, get("/api/v1/conversations/unread"))).andExpect(jsonPath("$.unread").value(expected));
	}

	private ResultActions send(String token, long id, String text) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/conversations/" + id + "/messages")), "{\"text\": \"%s\"}".formatted(text)));
	}

	private ResultActions markRead(String token, long id, long messageId) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/conversations/" + id + "/read")), "{\"messageId\": %d}".formatted(messageId)));
	}

	private long start(String token, long classId, long studentId, Long parentId, String text) throws Exception {
		return read(mvc.perform(json(as(token, post("/api/v1/conversations")), body(classId, studentId, parentId, text)))
				.andExpect(status().isCreated()), "$.conversationId");
	}

	private ResultActions first(String token, long classId, long studentId, Long parentId) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/conversations")), body(classId, studentId, parentId, "First")));
	}

	private static String body(long classId, long studentId, Long parentId, String text) {
		return "{\"classId\": %d, \"studentId\": %d, \"parentId\": %s, \"text\": \"%s\"}".formatted(classId, studentId, parentId, text);
	}
}
