package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.service.fee.FeeChargingService;

/** Monthly fees, payments, receipts and waivers (FEE-1 to FEE-14). */
class FeeTests extends ClassTestBase {

	private static final YearMonth MONTH = YearMonth.from(TODAY);

	@Autowired
	private FeeChargingService charging;

	@Test
	void eachEnrolmentIsChargedOncePerMonth() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		long nimal = newStudent("Nimal");
		enrol(maths, nimal, false).andExpect(status().isCreated());
		LocalDate tenth = MONTH.atDay(10);
		LocalDate due = TODAY.getDayOfMonth() == 1 || tenth.isAfter(TODAY.plusDays(7)) ? tenth : TODAY.plusDays(7);
		fees(nimal).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].month").value(MONTH.toString()))
				.andExpect(jsonPath("$.items[0].amount").value(2000)).andExpect(jsonPath("$.items[0].dueDate").value(due.toString()))
				.andExpect(jsonPath("$.items[0].status").value(due.isBefore(TODAY) ? "OVERDUE" : "UNPAID"));

		// A student from an earlier month, whose fee is missing.
		jdbc.update("delete from fee_record where institute_id = ?", institute.getId());
		jdbc.update("update enrolment set start_date = ? where institute_id = ?", MONTH.minusMonths(1).atDay(5), institute.getId());
		charging.chargeMissing();
		charging.chargeMissing();
		fees(nimal).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].amount").value(2000))
				.andExpect(jsonPath("$.items[0].dueDate").value(tenth.toString()));

		// A new class fee changes only later months.
		mvc.perform(json(as(office, patch("/api/v1/classes/" + maths)), classBody(0, "Maths 10", teacher, "3000", 30, TODAY, "ACTIVE")))
				.andExpect(status().isOk());
		fees(nimal).andExpect(jsonPath("$.items[0].amount").value(2000));
	}

	@Test
	void theFirstMonthFollowsTheRuleOfTheInstitute() throws Exception {
		// A weekday that comes four times this month, joined before its third class.
		DayOfWeek day = Stream.of(DayOfWeek.values()).filter(each -> datesOf(each).size() == 4).findFirst().orElseThrow();
		LocalDate join = datesOf(day).get(2);
		long maths = newClass("Maths 10", teacher, 30);
		addSlot(maths, day.getValue(), "16:00", "18:00", hall).andExpect(status().isCreated());
		jdbc.update("update timetable_slot set valid_from = ? where institute_id = ?", MONTH.atDay(1), institute.getId());
		long nimal = newStudent("Nimal");
		enrol(maths, nimal, false).andExpect(status().isCreated());
		jdbc.update("update enrolment set start_date = ? where institute_id = ?", join, institute.getId());

		chargeAgain("PRO_RATA");
		LocalDate due = join.plusDays(7).isAfter(MONTH.atDay(10)) ? join.plusDays(7) : MONTH.atDay(10);
		fees(nimal).andExpect(jsonPath("$.items[0].amount").value(1000)).andExpect(jsonPath("$.items[0].dueDate").value(due.toString()));
		chargeAgain("FREE_JOIN_MONTH");
		fees(nimal).andExpect(jsonPath("$.items[0].amount").value(0)).andExpect(jsonPath("$.items[0].status").value("FREE"));
		// The rule changes, but this month was already decided.
		jdbc.update("update institute_setting set join_fee_rule = 'FULL_MONTH' where institute_id = ?", institute.getId());
		charging.chargeMissing();
		fees(nimal).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].amount").value(0));
	}

	@Test
	void partPaymentsCompleteTheFeeAndGetTheirOwnReceipts() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		long fee = feeOf(nimal);
		String key = UUID.randomUUID().toString();
		long first = paid(pay(nimal, fee, "1500", key)
				.andExpect(jsonPath("$.payment.receiptNo").value(1)).andExpect(jsonPath("$.items[0].className").value("Maths 10"))
				.andExpect(jsonPath("$.items[0].month").value(MONTH.toString())).andExpect(jsonPath("$.payment.receivedBy").value("Test OFFICE")));
		// A double click gives the same receipt.
		assertThat(paid(pay(nimal, fee, "1500", key))).isEqualTo(first);
		fees(nimal).andExpect(jsonPath("$.items[0].status").value("PARTLY_PAID")).andExpect(jsonPath("$.items[0].balance").value(500));
		refused(pay(nimal, fee, "500.01", null), "PAYMENT_EXCEEDS_BALANCE");
		paid(pay(nimal, fee, "500", null).andExpect(jsonPath("$.payment.receiptNo").value(2)));
		fees(nimal).andExpect(jsonPath("$.items[0].status").value("PAID"));
		refused(pay(nimal, fee, "1", null), "PAYMENT_EXCEEDS_BALANCE");

		for (String amount : List.of("0", "-5", "1.005")) {
			pay(nimal, fee, amount, null).andExpect(status().isBadRequest());
		}
		refused(send("/payments", """
				{"studentId": %d, "method": "BANK_TRANSFER", "reference": " ", "key": "%s", "items": [{"feeRecordId": %d, "amount": 1}]}"""
				.formatted(nimal, UUID.randomUUID(), fee)), "REFERENCE_REQUIRED");
		mvc.perform(as(office, get("/api/v1/payments").param("search", "2"))).andExpect(jsonPath("$.items[0].receiptNo").value(2));
	}

	@Test
	void aChangedPaymentIsNotMistakenForTheFirstOne() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		long nimal = enrolled("Nimal", maths);
		long sunil = enrolled("Sunil", maths);
		String key = UUID.randomUUID().toString();
		paid(pay(nimal, feeOf(nimal), "500", key));
		for (ResultActions changed : List.of(pay(sunil, feeOf(sunil), "500", key), pay(nimal, feeOf(nimal), "600", key))) {
			changed.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_KEY_REUSED"));
		}
		assertThat(count("payment where institute_id = ?", institute.getId())).isEqualTo(1);
	}

	@Test
	void onePaymentCoversSeveralFeesOrNone() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		long maths = feeOf(nimal);
		enrol(newClass("Science 10", newTeacher(), 30), nimal, true).andExpect(status().isCreated());
		long science = read(fees(nimal), "$.items[1].id");
		String body = """
				{"studentId": %d, "method": "CASH", "key": "%s", "items": [{"feeRecordId": %d, "amount": 1200},
				 {"feeRecordId": %d, "amount": 2000}, {"feeRecordId": %d, "amount": %s}]}""";
		refused(send("/payments", body.formatted(nimal, UUID.randomUUID(), maths, science, maths, "801")), "PAYMENT_EXCEEDS_BALANCE");
		fees(nimal).andExpect(jsonPath("$.items[*].status", contains("UNPAID", "UNPAID")));
		String owner = tokenFor(institute, Role.OWNER);
		paid(mvc.perform(json(as(owner, post("/api/v1/payments")), body.formatted(nimal, UUID.randomUUID(), maths, science, maths, "800")))
				.andExpect(jsonPath("$.payment.amount").value(4000)).andExpect(jsonPath("$.items.length()").value(2)));
		fees(nimal).andExpect(jsonPath("$.items[*].status", contains("PAID", "PAID")));
	}

	@Test
	void theJobChargesEveryInstituteFromItsOwnClasses() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		Institute first = institute;
		String firstOffice = office;
		use(newInstitute());
		long sunil = enrolled("Sunil", newClass("Maths 10", teacher, 30));
		jdbc.update("delete from fee_record where institute_id in (?, ?)", first.getId(), institute.getId());
		charging.chargeMissing();
		fees(sunil).andExpect(jsonPath("$.items[*].studentName", contains("Sunil")));
		mvc.perform(as(firstOffice, get("/api/v1/fee-records?studentId=" + nimal))).andExpect(jsonPath("$.totalItems").value(1));
		assertThat(count("fee_record where institute_id = ?", first.getId())).isEqualTo(1);
	}

	@Test
	void theSameBalanceIsNeverPaidTwice() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		long fee = feeOf(nimal);
		List<Integer> answers = Collections.nCopies(4, "2000").parallelStream().map(amount -> {
			try {
				return pay(nimal, fee, amount, null).andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(answers).containsExactlyInAnyOrder(201, 400, 400, 400);
		// The refused payments used no receipt number.
		long sunil = enrolled("Sunil", newClass("Science 10", newTeacher(), 30));
		pay(sunil, feeOf(sunil), "100", null).andExpect(jsonPath("$.payment.receiptNo").value(2));
	}

	@Test
	void aVoidedPaymentKeepsItsNumberAndGivesTheBalanceBack() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		long payment = paid(pay(nimal, feeOf(nimal), "2000", null));
		send("/payments/" + payment + "/void", "{\"reason\": \" \"}").andExpect(status().isBadRequest());
		send("/payments/" + payment + "/void", "{\"reason\": \"Wrong student\"}").andExpect(status().isOk())
				.andExpect(jsonPath("$.payment.voided").value(true)).andExpect(jsonPath("$.payment.receiptNo").value(1))
				.andExpect(jsonPath("$.voidReason").value("Wrong student"));
		send("/payments/" + payment + "/void", "{\"reason\": \"Again\"}").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_VOID"));
		fees(nimal).andExpect(jsonPath("$.items[0].balance").value(2000)).andExpect(jsonPath("$.items[0].paid").value(0));
		summary(null).andExpect(jsonPath("$.collected").value(0)).andExpect(jsonPath("$.outstanding").value(2000));
		assertThat(count("audit_log where institute_id = ? and action = 'PAYMENT_VOIDED' and reason = 'Wrong student' "
				+ "and new_values->>'$.amount' = 'Rs. 2,000.00'", institute.getId())).isEqualTo(1);
	}

	@Test
	void aWaiverNeedsAReasonAndABalance() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		long fee = feeOf(nimal);
		waive(fee, "500", "2000", " ").andExpect(status().isBadRequest());
		refused(waive(fee, "2000.01", "2000", "Hardship"), "WAIVER_EXCEEDS_BALANCE");
		waive(fee, "500", "2000", "Hardship").andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(1500));
		// Sent again after a lost answer.
		waive(fee, "500", "2000", "Hardship").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_BALANCE_CHANGED"));
		paid(pay(nimal, fee, "1500", null));
		fees(nimal).andExpect(jsonPath("$.items[0].status").value("PAID"));
		summary(null).andExpect(jsonPath("$.billed").value(2000)).andExpect(jsonPath("$.collected").value(1500))
				.andExpect(jsonPath("$.waived").value(500)).andExpect(jsonPath("$.outstanding").value(0));
		assertThat(count("audit_log where institute_id = ? and action = 'FEE_WAIVED' and reason = 'Hardship'", institute.getId())).isEqualTo(1);

		long sunil = enrolled("Sunil", newClass("Science 10", newTeacher(), 30));
		waive(feeOf(sunil), "2000", "2000", "Scholarship").andExpect(jsonPath("$.status").value("WAIVED"));
	}

	@Test
	void theListShowsWhoHasPaid() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		long science = newClass("Science 10", newTeacher(), 30);
		long nimal = enrolled("Nimal", maths);
		long sunil = enrolled("Sunil", maths);
		enrol(science, sunil, true).andExpect(status().isCreated());
		paid(pay(nimal, feeOf(nimal), "2000", null));
		jdbc.update("update fee_record f join enrolment e on e.id = f.enrolment_id set f.due_date = ? where e.class_id = ?",
				TODAY.minusDays(1), science);

		String month = "month=" + MONTH;
		list(month).andExpect(jsonPath("$.items[*].studentName", contains("Nimal", "Sunil", "Sunil")));
		list(month + "&toPay=true").andExpect(jsonPath("$.items[*].className", contains("Maths 10", "Science 10")));
		list(month + "&status=PAID").andExpect(jsonPath("$.items[*].studentName", contains("Nimal")));
		list(month + "&status=OVERDUE").andExpect(jsonPath("$.items[*].className", contains("Science 10")));
		list(month + "&search=nim&classId=" + maths).andExpect(jsonPath("$.totalItems").value(1));
		list("month=" + MONTH.minusMonths(1)).andExpect(jsonPath("$.items", empty()));
		list(month + "&size=2&page=1&sort=wrong").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.totalItems").value(3));
		summary(maths).andExpect(jsonPath("$.billed").value(4000)).andExpect(jsonPath("$.outstanding").value(2000));
	}

	@Test
	void leavingRemovesOnlyFeesOfMonthsWithoutTheStudent() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		long nimal = newStudent("Nimal");
		// Added by mistake and removed on the same day.
		long mistake = id(enrol(maths, nimal, false));
		end(maths, mistake, TODAY);
		fees(nimal).andExpect(jsonPath("$.items", empty()));

		long enrolment = id(enrol(maths, nimal, false));
		paid(pay(nimal, feeOf(nimal), "500", null));
		end(maths, enrolment, TODAY);
		fees(nimal).andExpect(jsonPath("$.items[0].paid").value(500));
		// Back in the same month: the first fee still counts.
		enrol(maths, nimal, false).andExpect(status().isCreated());
		charging.chargeMissing();
		fees(nimal).andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void parentsAreToldOfAPaymentIfTheInstituteWantsIt() throws Exception {
		String mobile = randomMobile();
		long nimal = child("Nimal", mobile, newClass("Maths 10", teacher, 30));
		long fee = feeOf(nimal);
		paid(pay(nimal, fee, "500", null));
		assertThat(count("sms_message where recipient = ? and event_type = 'PAYMENT_RECEIVED'", mobile)).isZero();
		setting("FULL_MONTH");
		jdbc.update("update institute_setting set payment_sms_enabled = true where institute_id = ?", institute.getId());
		paid(pay(nimal, fee, "1000.5", null));
		assertThat(jdbc.queryForList("select text from sms_message where recipient = ? and event_type = 'PAYMENT_RECEIVED'", String.class, mobile))
				.containsExactly("Test Institute: Rs. 1,000.50 received for Nimal. Receipt 000002. Thank you.");
	}

	@Test
	void familiesSeeOnlyTheirOwnFees() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		String mobile = randomMobile();
		long nimal = child("Nimal", mobile, maths);
		long sunil = child("Sunil", randomMobile(), maths);
		long own = paid(pay(nimal, feeOf(nimal), "500", null));
		long other = paid(pay(sunil, feeOf(sunil), "700", null));
		send("/payments/" + own + "/void", "{\"reason\": \"Typed wrongly\"}").andExpect(status().isOk());

		String parent = tokenOf(institute, jdbc.queryForObject("select user_id from parent where institute_id = ? and mobile = ?",
				Long.class, institute.getId(), mobile));
		String student = tokenOf(institute, jdbc.queryForObject("select user_id from student where id = ?", Long.class, nimal));
		for (String token : List.of(parent, student)) {
			mine(token, "/fees?studentId=" + nimal).andExpect(jsonPath("$.items[*].studentName", contains("Nimal")));
			mine(token, "/payments?studentId=" + nimal).andExpect(jsonPath("$.items[*].id", contains((int) own)));
			mine(token, "/payments/" + own + "/receipt").andExpect(jsonPath("$.payment.voided").value(true))
					.andExpect(jsonPath("$.voidReason").isEmpty());
			mine(token, "/payments/" + other + "/receipt").andExpect(status().isNotFound());
			forbiddenForStaffPages(token, own, feeOf(sunil));
		}
		mine(parent, "/fees?studentId=" + sunil).andExpect(status().isNotFound());
		mine(parent, "/payments?studentId=" + sunil).andExpect(status().isNotFound());
		mine(parent, "/fees").andExpect(status().isNotFound());
		// The student ID is ignored for a student.
		mine(student, "/fees?studentId=" + sunil).andExpect(jsonPath("$.items[*].studentName", contains("Nimal")));
		forbiddenForStaffPages(tokenFor(institute, Role.TEACHER), own, feeOf(sunil));
		for (String path : List.of("/fees", "/payments", "/payments/" + own + "/receipt")) {
			mine(office, path).andExpect(status().isForbidden());
		}
	}

	@Test
	void institutesDoNotSeeEachOther() throws Exception {
		long nimal = enrolled("Nimal", newClass("Maths 10", teacher, 30));
		long fee = feeOf(nimal);
		long payment = paid(pay(nimal, fee, "500", null));
		Institute first = institute;

		use(newInstitute());
		long own = enrolled("Sunil", newClass("Maths 10", teacher, 30));
		list("").andExpect(jsonPath("$.items[*].studentName", contains("Sunil")));
		summary(null).andExpect(jsonPath("$.billed").value(2000)).andExpect(jsonPath("$.collected").value(0));
		mvc.perform(as(office, get("/api/v1/payments"))).andExpect(jsonPath("$.items", empty()));
		mvc.perform(as(office, get("/api/v1/payments/" + payment + "/receipt"))).andExpect(status().isNotFound());
		send("/payments/" + payment + "/void", "{\"reason\": \"x\"}").andExpect(status().isNotFound());
		waive(fee, "1", "500", "x").andExpect(status().isNotFound());
		pay(nimal, fee, "1", null).andExpect(status().isNotFound());
		pay(own, fee, "1", null).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FEE_NOT_FOUND"));
		// Each institute has its own receipt numbers.
		pay(own, feeOf(own), "1", null).andExpect(jsonPath("$.payment.receiptNo").value(1));
		// Another student's fee in the same institute is refused in the same way.
		long amara = enrolled("Amara", newClass("Science 10", newTeacher(), 30));
		pay(amara, feeOf(own), "1", null).andExpect(status().isNotFound());
		assertThat(count("payment where institute_id = ?", first.getId())).isEqualTo(1);
	}

	private void forbiddenForStaffPages(String token, long payment, long fee) throws Exception {
		for (String path : List.of("/fee-records", "/fee-records/summary?month=" + MONTH, "/payments", "/payments/" + payment + "/receipt")) {
			mvc.perform(as(token, get("/api/v1" + path))).andExpect(status().isForbidden());
		}
		for (String path : List.of("/payments/" + payment + "/void", "/fee-records/" + fee + "/waivers")) {
			mvc.perform(json(as(token, post("/api/v1" + path)), "{\"amount\": 1, \"balance\": 1, \"reason\": \"x\"}")).andExpect(status().isForbidden());
		}
		mvc.perform(json(as(token, post("/api/v1/payments")), payment(1, fee, "1", UUID.randomUUID().toString()))).andExpect(status().isForbidden());
	}

	private static List<LocalDate> datesOf(DayOfWeek day) {
		return MONTH.atDay(1).datesUntil(MONTH.atEndOfMonth().plusDays(1)).filter(date -> date.getDayOfWeek() == day).toList();
	}

	private void setting(String rule) {
		jdbc.update("delete from institute_setting where institute_id = ?", institute.getId());
		jdbc.update("insert into institute_setting (institute_id, join_fee_rule, due_day, late_after_min, absent_after_min, show_rank, "
				+ "attendance_alert_rate, student_ai_enabled, student_ai_daily_limit, payment_sms_enabled, created_at, updated_at) values (?, ?, 10, 15, 30, false, 75, false, 5, false, now(6), now(6))",
				institute.getId(), rule);
	}

	private void chargeAgain(String rule) {
		setting(rule);
		jdbc.update("delete from fee_record where institute_id = ?", institute.getId());
		charging.chargeMissing();
	}

	private long enrolled(String name, long classId) throws Exception {
		long student = newStudent(name);
		enrol(classId, student, false).andExpect(status().isCreated());
		return student;
	}

	private long child(String name, String parentMobile, long classId) throws Exception {
		long student = id(send("/students", """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10, "address": "Colombo",
				 "mobile": null, "consentGiven": true, "allowDuplicate": true,
				 "parents": [{"id": null, "fullName": "Parent", "mobile": "%s", "relationship": "MOTHER", "primary": true}]}"""
				.formatted(name, parentMobile)));
		enrol(classId, student, false).andExpect(status().isCreated());
		return student;
	}

	private void end(long classId, long enrolment, LocalDate day) throws Exception {
		send("/classes/" + classId + "/enrolments/" + enrolment + "/end", "{\"endDate\": \"%s\"}".formatted(day)).andExpect(status().isOk());
	}

	private ResultActions list(String query) throws Exception {
		return mvc.perform(as(office, get("/api/v1/fee-records?" + query)));
	}

	private ResultActions fees(long student) throws Exception {
		return list("studentId=" + student).andExpect(status().isOk());
	}

	private long feeOf(long student) throws Exception {
		return read(fees(student), "$.items[0].id");
	}

	private ResultActions summary(Long classId) throws Exception {
		return mvc.perform(as(office, get("/api/v1/fee-records/summary?month=" + MONTH + (classId == null ? "" : "&classId=" + classId))))
				.andExpect(status().isOk());
	}

	private ResultActions mine(String token, String path) throws Exception {
		return mvc.perform(as(token, get("/api/v1/me" + path)));
	}

	private static String payment(long student, long fee, String amount, String key) {
		return """
				{"studentId": %d, "method": "CASH", "key": "%s", "items": [{"feeRecordId": %d, "amount": %s}]}"""
				.formatted(student, key, fee, amount);
	}

	private ResultActions pay(long student, long fee, String amount, String key) throws Exception {
		return send("/payments", payment(student, fee, amount, key == null ? UUID.randomUUID().toString() : key));
	}

	private static long paid(ResultActions result) throws Exception {
		return read(result.andExpect(status().isCreated()), "$.payment.id");
	}

	private ResultActions waive(long fee, String amount, String balance, String reason) throws Exception {
		return send("/fee-records/" + fee + "/waivers", "{\"amount\": %s, \"balance\": %s, \"reason\": \"%s\"}".formatted(amount, balance, reason));
	}

	private static void refused(ResultActions result, String code) throws Exception {
		result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
	}
}
