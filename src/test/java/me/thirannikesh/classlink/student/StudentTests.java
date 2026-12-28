package me.thirannikesh.classlink.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;

class StudentTests extends IntegrationTest {

	private static final String CHILD = "2012-05-14";
	private static final String ADULT = "2000-05-14";
	private static final String MOTHER = parent(null, "Kamala Perera", "0771234567", true);

	private Institute institute;
	private String office;

	@BeforeEach
	void createInstitute() {
		institute = newInstitute();
		office = tokenFor(institute, Role.OFFICE);
	}

	@Test
	void officeRegistersStudentsWithTheirOwnNumbers() throws Exception {
		String code = institute.getCode().toUpperCase();
		create(office, "Nimal Perera", CHILD, MOTHER).andExpect(status().isCreated())
				.andExpect(jsonPath("$.studentNo").value(code + "-00001"))
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.parents[0].mobile").value("+94771234567"));
		create(office, "Sunil Perera", CHILD, MOTHER).andExpect(jsonPath("$.studentNo").value(code + "-00002"));

		assertThat(jdbc.queryForObject("select count(*) from parent where institute_id = ?", Integer.class,
				institute.getId())).isEqualTo(1);
		assertThat(jdbc.queryForList("select consent_by from student where institute_id = ?", String.class,
				institute.getId())).containsOnly("Kamala Perera");
	}

	@Test
	void simultaneousRegistrationsGetDifferentNumbers() throws Exception {
		Set<String> numbers = ConcurrentHashMap.newKeySet();
		List<Thread> threads = IntStream.range(0, 8).mapToObj(i -> new Thread(() -> {
			try {
				numbers.add(JsonPath.read(create(office, "Student " + i, ADULT, "").andReturn().getResponse()
						.getContentAsString(), "$.studentNo"));
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		})).toList();
		threads.forEach(Thread::start);
		for (Thread thread : threads) {
			thread.join();
		}
		assertThat(numbers).hasSize(8);
	}

	@Test
	void childrenNeedOnePrimaryParentAndConsent() throws Exception {
		create(office, "Nimal", CHILD, "").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PARENT_REQUIRED"));
		create(office, "Nimal", ADULT, "").andExpect(status().isCreated());
		create(office, "Nimal", CHILD, parent(null, "Kamala", "0771234567", false))
				.andExpect(jsonPath("$.code").value("ONE_PRIMARY_PARENT"));
		create(office, "Nimal", CHILD, MOTHER + "," + parent(null, "Kamala Perera", "+94771234567", false))
				.andExpect(jsonPath("$.code").value("DUPLICATE_PARENT"));
		mvc.perform(json(as(office, post("/api/v1/students")),
				body("Nimal", CHILD, MOTHER, "\"consentGiven\": false, \"allowDuplicate\": false")))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields[0].field").value("consentGiven"));
	}

	@Test
	void aRepeatedStudentNeedsConfirmation() throws Exception {
		create(office, "Nimal Perera", CHILD, MOTHER).andExpect(status().isCreated());
		create(office, "nimal perera", CHILD, MOTHER).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("POSSIBLE_DUPLICATE"));
		mvc.perform(json(as(office, post("/api/v1/students")), body("Nimal Perera", CHILD, MOTHER,
				"\"consentGiven\": true, \"allowDuplicate\": true"))).andExpect(status().isCreated());
	}

	@Test
	void aMobileUsedByAnotherParentIsNotLinkedSilently() throws Exception {
		create(office, "Nimal Perera", CHILD, MOTHER).andExpect(status().isCreated());
		create(office, "Ravi Silva", CHILD, parent(null, "Sita Silva", "0771234567", true))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PARENT_EXISTS"));

		mvc.perform(as(office, get("/api/v1/parents").param("mobile", "077 123 4567"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.fullName").value("Kamala Perera"));
		mvc.perform(as(office, get("/api/v1/parents").param("mobile", "0777777777")))
				.andExpect(status().isNotFound());
	}

	@Test
	void studentsAreFoundByNameNumberMobileGradeAndStatus() throws Exception {
		create(office, "Nimal Perera", CHILD, MOTHER);
		create(office, "Ravi Silva", ADULT, "");

		expectFound(2, "search", "");
		expectFound(1, "search", "nimal");
		expectFound(1, "search", "-00002");
		expectFound(1, "search", "077 123 45");
		expectFound(2, "search", "0712222222");
		expectFound(0, "search", "0799999999");
		expectFound(2, "grade", "10");
		expectFound(0, "grade", "11");
		expectFound(0, "status", "INACTIVE");
	}

	@Test
	void officeEditsAStudent() throws Exception {
		String created = create(office, "Nimal Perera", CHILD, MOTHER).andReturn().getResponse()
				.getContentAsString();
		int id = JsonPath.read(created, "$.id");
		int parentId = JsonPath.read(created, "$.parents[0].id");
		String father = parent(null, "Sunil Perera", "0777654321", true);

		update(office, id, 0, father + "," + parent(parentId, "Kamala P", "0770000001", false), "ACTIVE")
				.andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.parents.length()").value(2));
		update(office, id, 0, father, "ACTIVE").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
		update(office, id, 1, father, "INACTIVE").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INACTIVE"))
				.andExpect(jsonPath("$.parents.length()").value(1));
		mvc.perform(as(office, get("/api/v1/students/" + id))).andExpect(status().isOk())
				.andExpect(jsonPath("$.parents[0].fullName").value("Sunil Perera"))
				.andExpect(jsonPath("$.version").value(2));
	}

	@Test
	void anotherInstituteSeesAndChangesNothing() throws Exception {
		String created = create(office, "Nimal Perera", CHILD, MOTHER).andReturn().getResponse()
				.getContentAsString();
		int id = JsonPath.read(created, "$.id");
		Institute other = newInstitute();
		String otherOffice = tokenFor(other, Role.OFFICE);

		mvc.perform(as(otherOffice, get("/api/v1/students"))).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(as(otherOffice, get("/api/v1/students/" + id))).andExpect(status().isNotFound());
		update(otherOffice, id, 0, MOTHER, "INACTIVE").andExpect(status().isNotFound());
		mvc.perform(as(otherOffice, get("/api/v1/parents").param("mobile", "0771234567")))
				.andExpect(status().isNotFound());
		// The same people may be registered at both institutes, and numbering is separate.
		create(otherOffice, "Nimal Perera", CHILD, MOTHER).andExpect(status().isCreated())
				.andExpect(jsonPath("$.studentNo").value(other.getCode().toUpperCase() + "-00001"));
		mvc.perform(as(office, get("/api/v1/students/" + id))).andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@Test
	void onlyOwnersAndOfficeStaffHaveAccess() throws Exception {
		int id = JsonPath.read(create(tokenFor(institute, Role.OWNER), "Nimal Perera", CHILD, MOTHER)
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
		for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
			String token = tokenFor(institute, role);
			mvc.perform(as(token, get("/api/v1/students"))).andExpect(status().isForbidden());
			mvc.perform(as(token, get("/api/v1/parents").param("mobile", "0771234567")))
					.andExpect(status().isForbidden());
			create(token, "Ravi", CHILD, MOTHER).andExpect(status().isForbidden());
			mvc.perform(as(token, get("/api/v1/students/" + id))).andExpect(status().isForbidden());
			update(token, id, 0, MOTHER, "INACTIVE").andExpect(status().isForbidden());
		}
	}

	private void expectFound(int count, String filter, String value) throws Exception {
		mvc.perform(as(office, get("/api/v1/students").param(filter, value))).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(count));
	}

	private ResultActions create(String token, String name, String birth, String parents) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/students")),
				body(name, birth, parents, "\"consentGiven\": true, \"allowDuplicate\": false")));
	}

	private ResultActions update(String token, int id, int version, String parents, String status)
			throws Exception {
		return mvc.perform(json(as(token, patch("/api/v1/students/" + id)), body("Nimal Perera", CHILD, parents,
				"\"version\": %d, \"status\": \"%s\"".formatted(version, status))));
	}

	private static String body(String name, String birth, String parents, String more) {
		return """
				{"fullName": "%s", "dateOfBirth": "%s", "gender": "MALE", "school": "Royal College", "grade": 10,
				 "address": "12 Main Street, Colombo", "mobile": "0712222222", "parents": [%s], %s}"""
				.formatted(name, birth, parents, more);
	}

	private static String parent(Integer id, String name, String mobile, boolean primary) {
		return """
				{"id": %s, "fullName": "%s", "mobile": "%s", "relationship": "MOTHER", "primary": %b}"""
				.formatted(id, name, mobile, primary);
	}
}
