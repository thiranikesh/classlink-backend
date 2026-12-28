package me.thirannikesh.classlink.student;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import me.thirannikesh.classlink.IntegrationTest;

/** V3 and V4 give logins to people registered before logins existed. Uses its own short-lived database. */
class StudentLoginMigrationTests extends IntegrationTest {

	@Value("${spring.datasource.url}")
	private String url;
	@Value("${spring.datasource.username}")
	private String username;
	@Value("${spring.datasource.password}")
	private String password;

	private String database;
	private DriverManagerDataSource source;
	private JdbcTemplate old;

	@BeforeEach
	void createDatabase() {
		String current = jdbc.queryForObject("select database()", String.class);
		database = current + "_migration";
		jdbc.execute("drop database if exists `" + database + "`");
		jdbc.execute("create database `" + database + "`");
		source = new DriverManagerDataSource(url.replace("/" + current, "/" + database), username, password);
		old = new JdbcTemplate(source);
		assertThat(old.queryForObject("select database()", String.class)).isEqualTo(database);
		migrateTo("2");
	}

	@AfterEach
	void dropDatabase() {
		jdbc.execute("drop database if exists `" + database + "`");
	}

	@Test
	void peopleRegisteredEarlierGetLoginsInTheirOwnInstitute() {
		for (int institute = 1; institute <= 2; institute++) {
			old.update("insert into institute (id, code, name, address, contact_phone, status, sms_limit, ai_limit, "
					+ "created_at, updated_at) values (?, ?, 'Name', 'Colombo', '+94112345678', 'ACTIVE', 1, 1, now(), "
					+ "now())", institute, "abc" + institute);
		}
		// The same mother has children at both institutes, but her child at the second one has left.
		parent(11, 1, "+94771111111");
		parent(12, 1, "+94772222222");
		parent(21, 2, "+94771111111");
		student(101, 1, "ABC1-00001", null, "ACTIVE");
		student(102, 1, "ABC1-00002", "+94773333333", "INACTIVE");
		student(201, 2, "ABC2-00001", null, "INACTIVE");
		link(1, 101, 12, false);
		link(1, 101, 11, true);
		link(1, 102, 12, true);
		link(2, 201, 21, true);

		migrateTo("4");

		assertThat(login("student", 101)).isEqualTo("1 abc1-00001 STUDENT +94771111111 ACTIVE");
		assertThat(login("student", 102)).isEqualTo("1 abc1-00002 STUDENT +94773333333 INACTIVE");
		assertThat(login("student", 201)).isEqualTo("2 abc2-00001 STUDENT +94771111111 INACTIVE");
		assertThat(login("parent", 11)).isEqualTo("1 +94771111111 PARENT +94771111111 ACTIVE");
		assertThat(login("parent", 12)).isEqualTo("1 +94772222222 PARENT +94772222222 ACTIVE");
		assertThat(login("parent", 21)).isEqualTo("2 +94771111111 PARENT +94771111111 INACTIVE");
		assertThat(old.queryForObject("select count(*) from user_account", Integer.class)).isEqualTo(6);
		assertThat(old.queryForObject("""
				select count(*) from audit_log a join user_account u on u.id = a.record_id
				and u.institute_id = a.institute_id where a.action = 'ACCOUNT_CREATED'""", Integer.class)).isEqualTo(6);
	}

	private void migrateTo(String version) {
		Flyway.configure().dataSource(source).locations("classpath:db/migration").target(version).load().migrate();
	}

	private void parent(int id, int institute, String mobile) {
		old.update("insert into parent (id, institute_id, full_name, mobile, created_at, updated_at) "
				+ "values (?, ?, 'Kamala', ?, now(), now())", id, institute, mobile);
	}

	private void student(int id, int institute, String number, String mobile, String status) {
		old.update("insert into student (id, institute_id, student_no, full_name, date_of_birth, school, grade, address, "
				+ "mobile, consent_by, consent_at, status, created_at, updated_at) values (?, ?, ?, 'Nimal', '2012-05-14', "
				+ "'Royal', 10, 'Colombo', ?, 'Kamala', now(), ?, now(), now())", id, institute, number, mobile, status);
	}

	private void link(int institute, int student, int parent, boolean primary) {
		old.update("insert into student_parent (institute_id, student_id, parent_id, relationship, is_primary, created_at) "
				+ "values (?, ?, ?, 'MOTHER', ?, now())", institute, student, parent, primary);
	}

	private String login(String table, int id) {
		return old.queryForObject("select concat_ws(' ', u.institute_id, u.username, u.role, u.mobile, u.status) from "
				+ table + " t join user_account u on u.id = t.user_id where t.id = ?", String.class, id);
	}
}
