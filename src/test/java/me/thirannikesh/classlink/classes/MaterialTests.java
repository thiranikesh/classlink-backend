package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import me.thirannikesh.classlink.entity.account.Role;

class MaterialTests extends ClassTestBase {

	private static final byte[] PDF = "%PDF-1.7 notes".getBytes();

	@Value("${classlink.storage.folder}")
	private Path storage;

	private long maths;
	private String owner;
	private String teacherToken;

	@BeforeEach
	void createClass() throws Exception {
		maths = newClass("Maths 10", teacher, 30);
		owner = tokenFor(institute, Role.OWNER);
		teacherToken = tokenOf(institute, teacher);
	}

	@Test
	void anEnrolledStudentDownloadsWhatTheTeacherUploads() throws Exception {
		String student = enrolledStudent();
		long id = id(upload(teacherToken, maths, "Algebra", "C:\\work\\වීජ ගණිතය.PDF", PDF)
				.andExpect(jsonPath("$.type").value("PDF")).andExpect(jsonPath("$.fileName").value("වීජ ගණිතය.pdf"))
				.andExpect(jsonPath("$.fileSize").value(PDF.length)).andExpect(jsonPath("$.filePath").doesNotExist()));

		mvc.perform(as(student, get("/api/v1/me/classes"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].name").value("Maths 10"))
				.andExpect(jsonPath("$[0].monthlyFee").doesNotExist());
		list(student, maths).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].title").value("Algebra"));
		file(student, id).andExpect(status().isOk()).andExpect(content().bytes(PDF))
				.andExpect(content().contentType("application/pdf"))
				.andExpect(header().string("Content-Disposition", containsString("attachment")))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"));
	}

	@Test
	void studentsSeeOnlyClassesTheyAttendToday() throws Exception {
		long id = id(upload(teacherToken, maths, "Algebra", "a.pdf", PDF));
		long studentId = newStudent("Amara");
		String student = studentToken(studentId);
		list(student, maths).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CLASS_NOT_FOUND"));
		file(student, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MATERIAL_NOT_FOUND"));

		enrol(maths, studentId, false).andExpect(status().isCreated());
		file(student, id).andExpect(status().isOk());
		jdbc.update("update enrolment set start_date = ? where student_id = ?", TODAY.plusDays(1), studentId);
		file(student, id).andExpect(status().isNotFound());
		jdbc.update("update enrolment set start_date = ?, end_date = ? where student_id = ?", TODAY.minusDays(5), TODAY,
				studentId);
		file(student, id).andExpect(status().isNotFound());
		mvc.perform(as(student, get("/api/v1/me/classes"))).andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void teachersReachOnlyTheirOwnClasses() throws Exception {
		long id = id(upload(teacherToken, maths, "Algebra", "a.pdf", PDF));
		String other = tokenFor(institute, Role.TEACHER);
		mvc.perform(as(other, get("/api/v1/me/classes"))).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(as(teacherToken, get("/api/v1/me/classes"))).andExpect(jsonPath("$[0].id").value(maths));
		list(other, maths).andExpect(status().isNotFound());
		upload(other, maths, "Mine", "a.pdf", PDF).andExpect(status().isNotFound());
		file(other, id).andExpect(status().isNotFound());
		edit(other, id, 0, "Mine").andExpect(status().isNotFound());
		mvc.perform(as(other, delete("/api/v1/materials/" + id))).andExpect(status().isNotFound());
	}

	@Test
	void rolesFollowThePermissionTable() throws Exception {
		long id = id(upload(owner, maths, "Algebra", "a.pdf", PDF));
		list(office, maths).andExpect(status().isOk());
		file(office, id).andExpect(status().isOk());
		String parent = tokenFor(institute, Role.PARENT);
		for (String token : new String[] { office, enrolledStudent(), parent }) {
			upload(token, maths, "No", "a.pdf", PDF).andExpect(status().isForbidden());
			edit(token, id, 0, "No").andExpect(status().isForbidden());
			mvc.perform(as(token, delete("/api/v1/materials/" + id))).andExpect(status().isForbidden());
		}
		list(parent, maths).andExpect(status().isForbidden());
		file(parent, id).andExpect(status().isForbidden());
		for (String token : new String[] { owner, office, parent }) {
			mvc.perform(as(token, get("/api/v1/me/classes"))).andExpect(status().isForbidden());
		}
		mvc.perform(get("/api/v1/materials/" + id + "/file")).andExpect(status().isUnauthorized());
	}

	@Test
	void anotherInstituteCannotReachMaterials() throws Exception {
		long id = id(upload(teacherToken, maths, "Algebra", "a.pdf", PDF));
		use(newInstitute());
		long theirs = newClass("Art 10", teacher, 30);
		long theirStudent = newStudent("Kasun");
		enrol(theirs, theirStudent, false).andExpect(status().isCreated());
		String otherTeacher = tokenOf(institute, teacher);
		String otherStudent = studentToken(theirStudent);
		for (String token : new String[] { otherTeacher, otherStudent }) {
			mvc.perform(as(token, get("/api/v1/me/classes"))).andExpect(jsonPath("$.length()").value(1))
					.andExpect(jsonPath("$[0].id").value(theirs));
		}
		for (String token : new String[] { tokenFor(institute, Role.OWNER), otherTeacher, otherStudent }) {
			list(token, maths).andExpect(status().isNotFound());
			file(token, id).andExpect(status().isNotFound());
		}
		for (String token : new String[] { tokenFor(institute, Role.OWNER), otherTeacher }) {
			upload(token, maths, "Mine", "a.pdf", PDF).andExpect(status().isNotFound());
			edit(token, id, 0, "Mine").andExpect(status().isNotFound());
			mvc.perform(as(token, delete("/api/v1/materials/" + id))).andExpect(status().isNotFound());
		}
		file(teacherToken, id).andExpect(status().isOk());
	}

	@Test
	void filesAreCheckedByTheirContent() throws Exception {
		refuse("page.pdf", "<script>alert(1)</script>".getBytes());
		refuse("empty.pdf", new byte[0]);
		refuse("archive.docx", zip("notes.txt"));
		refuse("slides.docx", zip("ppt/presentation.xml"));
		upload(owner, maths, "Word", "notes.docx", zip("word/document.xml")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.type").value("DOCX"));
		upload(owner, maths, "Word 365", "notes.docx", zip("word/document2.xml")).andExpect(status().isCreated());
		upload(owner, maths, "Old PDF", "old.pdf", "\n\n%PDF-1.4".getBytes()).andExpect(jsonPath("$.type").value("PDF"));
		upload(owner, maths, "Slides", "slides.pptx", zip("ppt/presentation.xml"))
				.andExpect(jsonPath("$.type").value("PPTX"));
		upload(owner, maths, "Photo", "photo.png", new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1 })
				.andExpect(jsonPath("$.fileName").value("photo.jpg"));
	}

	@Test
	void aMaterialIsAFileOrAWebLink() throws Exception {
		link("https://www.youtube.com/watch?v=abc").andExpect(status().isCreated())
				.andExpect(jsonPath("$.type").value("LINK"));
		for (String bad : new String[] { "javascript:alert(1)", "www.example.com", "ftp://example.com/a", "https://" }) {
			link(bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LINK"));
		}
		link(" ").andExpect(jsonPath("$.code").value("FILE_OR_LINK"));
		perform(teacherToken, form(maths, "Both").file(new MockMultipartFile("file", "a.pdf", null, PDF))
				.param("link", "https://example.com")).andExpect(jsonPath("$.code").value("FILE_OR_LINK"));
		perform(teacherToken, form(maths, " ").param("link", "https://example.com"))
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void editingChecksTheVersionAndDeletingRemovesTheFile() throws Exception {
		long id = id(upload(teacherToken, maths, "Algebra", "a.pdf", PDF));
		edit(teacherToken, id, 0, "Algebra 2").andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Algebra 2"));
		edit(teacherToken, id, 0, "Algebra 3").andExpect(status().isConflict());
		Path file = storage.resolve(jdbc.queryForObject("select file_path from material where id = ?", String.class, id));
		assertThat(file).exists();
		assertThat(file.toString()).contains(institute.getId().toString());

		mvc.perform(as(teacherToken, delete("/api/v1/materials/" + id))).andExpect(status().isNoContent());
		assertThat(Files.exists(file)).isFalse();
		file(teacherToken, id).andExpect(status().isNotFound());
	}

	private String enrolledStudent() throws Exception {
		long id = newStudent("Nimal");
		enrol(maths, id, false).andExpect(status().isCreated());
		return studentToken(id);
	}

	private String studentToken(long studentId) {
		return tokenOf(institute, jdbc.queryForObject("select user_id from student where id = ?", Long.class, studentId));
	}

	private void refuse(String name, byte[] content) throws Exception {
		upload(owner, maths, "Bad", name, content).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_FILE"));
	}

	private ResultActions upload(String token, long classId, String title, String name, byte[] content) throws Exception {
		return perform(token, form(classId, title).file(new MockMultipartFile("file", name, null, content)));
	}

	private ResultActions link(String link) throws Exception {
		return perform(teacherToken, form(maths, "Video").param("link", link));
	}

	private static MockMultipartHttpServletRequestBuilder form(long classId, String title) {
		MockMultipartHttpServletRequestBuilder form = multipart("/api/v1/classes/" + classId + "/materials");
		form.param("title", title);
		return form;
	}

	private ResultActions perform(String token, RequestBuilder form) throws Exception {
		return mvc.perform(((MockMultipartHttpServletRequestBuilder) form).header("Authorization", "Bearer " + token));
	}

	private ResultActions list(String token, long classId) throws Exception {
		return mvc.perform(as(token, get("/api/v1/classes/" + classId + "/materials")));
	}

	private ResultActions file(String token, long id) throws Exception {
		return mvc.perform(as(token, get("/api/v1/materials/" + id + "/file")));
	}

	private ResultActions edit(String token, long id, int version, String title) throws Exception {
		return mvc.perform(json(as(token, patch("/api/v1/materials/" + id)),
				"{\"version\": %d, \"title\": \"%s\"}".formatted(version, title)));
	}

	private static byte[] zip(String entry) throws Exception {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(output)) {
			zip.putNextEntry(new ZipEntry(entry));
			zip.write("text".getBytes());
		}
		return output.toByteArray();
	}
}
