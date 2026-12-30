package me.thirannikesh.classlink.service.impl.institute;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.PhoneNumbers;
import me.thirannikesh.classlink.dto.request.institute.SettingsRequest;
import me.thirannikesh.classlink.dto.response.institute.SettingsResponse;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.institute.SettingsService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class SettingsServiceImpl implements SettingsService {

	private final InstituteRepository institutes;
	private final InstituteSettingRepository settings;
	private final GradeBoundaryRepository grades;
	private final AuditService audit;
	private final EntityManager entityManager;

	@Override
	@Transactional(readOnly = true)
	public SettingsResponse get() {
		return toResponse(currentInstitute(), currentSetting());
	}

	@Override
	@Transactional
	public SettingsResponse update(SettingsRequest request) {
		check(request);
		Institute institute = currentInstitute();
		InstituteSetting setting = currentSetting();
		if (setting.getVersion() != request.version()) {
			throw new ConflictException("RECORD_CHANGED",
					"Someone else changed this record. Reload it and try again");
		}
		Map<String, Object> before = values(toResponse(institute, setting));

		institute.setName(request.name().trim());
		institute.setAddress(request.address().trim());
		institute.setContactPhone(PhoneNumbers.phone(request.contactPhone()));
		institute.setReceiptFooter(request.receiptFooter());
		setting.setJoinFeeRule(request.joinFeeRule());
		setting.setDueDay(request.dueDay());
		setting.setLateAfterMin(request.lateAfterMin());
		setting.setAbsentAfterMin(request.absentAfterMin());
		setting.setShowRank(request.showRank());
		setting.setAttendanceAlertRate(request.attendanceAlertRate());
		setting.setStudentAiEnabled(request.studentAiEnabled());
		setting.setStudentAiDailyLimit(request.studentAiDailyLimit());
		setting.setPaymentSmsEnabled(request.paymentSmsEnabled());
		setting.setArrivalSmsEnabled(request.arrivalSmsEnabled());
		setting.setDepartureSmsEnabled(request.departureSmsEnabled());
		setting.setAbsenceSmsEnabled(request.absenceSmsEnabled());
		setting.setLatePaymentSmsEnabled(request.latePaymentSmsEnabled());
		setting.setFeeLockEnabled(request.feeLockEnabled());
		setting.setFeeLockDays(request.feeLockDays());
		setting.setAbsenceLockEnabled(request.absenceLockEnabled());
		setting.setAbsenceLockCount(request.absenceLockCount());
		// The version covers the whole form, so it must rise even when only a grade or the name changed.
		entityManager.lock(setting, LockModeType.OPTIMISTIC_FORCE_INCREMENT);

		grades.deleteAllInBatch();
		grades.saveAll(request.grades().stream()
				.map(grade -> new GradeBoundary(grade.grade().trim(), grade.minPercentage())).toList());
		entityManager.flush();

		SettingsResponse response = toResponse(institute, setting);
		recordChanges(before, values(response), institute.getId());
		return response;
	}

	private static void check(SettingsRequest request) {
		if (request.absentAfterMin() <= request.lateAfterMin()) {
			throw new BusinessRuleException("ABSENT_BEFORE_LATE",
					"The absent time must be later than the late time");
		}
		List<SettingsRequest.Grade> grades = request.grades();
		boolean repeated = grades.stream().map(grade -> grade.grade().trim().toUpperCase()).distinct().count()
				!= grades.size()
				|| grades.stream().map(SettingsRequest.Grade::minPercentage).distinct().count() != grades.size();
		boolean startsAtZero = grades.stream().anyMatch(grade -> grade.minPercentage() == 0);
		if (repeated || !startsAtZero) {
			throw new BusinessRuleException("INVALID_GRADES",
					"Each grade and percentage must be different, and the lowest grade must start at 0");
		}
	}

	private void recordChanges(Map<String, Object> before, Map<String, Object> after, long instituteId) {
		Map<String, Object> oldValues = new LinkedHashMap<>();
		Map<String, Object> newValues = new LinkedHashMap<>();
		after.forEach((name, value) -> {
			if (!Objects.equals(before.get(name), value)) {
				oldValues.put(name, before.get(name));
				newValues.put(name, value);
			}
		});
		if (!newValues.isEmpty()) {
			audit.record(AuditAction.SETTINGS_CHANGED, "institute", instituteId, oldValues, newValues, null);
		}
	}

	private static Map<String, Object> values(SettingsResponse response) {
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("name", response.name());
		values.put("address", response.address());
		values.put("contactPhone", response.contactPhone());
		values.put("receiptFooter", response.receiptFooter());
		values.put("joinFeeRule", response.joinFeeRule().name());
		values.put("dueDay", response.dueDay());
		values.put("lateAfterMin", response.lateAfterMin());
		values.put("absentAfterMin", response.absentAfterMin());
		values.put("showRank", response.showRank());
		values.put("attendanceAlertRate", response.attendanceAlertRate());
		values.put("studentAiEnabled", response.studentAiEnabled());
		values.put("studentAiDailyLimit", response.studentAiDailyLimit());
		values.put("paymentSmsEnabled", response.paymentSmsEnabled());
		values.put("arrivalSmsEnabled", response.arrivalSmsEnabled());
		values.put("departureSmsEnabled", response.departureSmsEnabled());
		values.put("absenceSmsEnabled", response.absenceSmsEnabled());
		values.put("latePaymentSmsEnabled", response.latePaymentSmsEnabled());
		values.put("feeLockEnabled", response.feeLockEnabled());
		values.put("feeLockDays", response.feeLockDays());
		values.put("absenceLockEnabled", response.absenceLockEnabled());
		values.put("absenceLockCount", response.absenceLockCount());
		values.put("grades", response.grades().stream()
				.map(grade -> grade.grade() + " " + grade.minPercentage()).toList().toString());
		return values;
	}

	private SettingsResponse toResponse(Institute institute, InstituteSetting setting) {
		return new SettingsResponse(setting.getVersion(), institute.getCode(), institute.getName(),
				institute.getAddress(), institute.getContactPhone(), institute.getReceiptFooter(), institute.getLogoPath() != null,
				setting.getJoinFeeRule(), setting.getDueDay(), setting.getLateAfterMin(),
				setting.getAbsentAfterMin(), setting.isShowRank(), setting.getAttendanceAlertRate(),
				setting.isStudentAiEnabled(), setting.getStudentAiDailyLimit(), setting.isPaymentSmsEnabled(),
				setting.isArrivalSmsEnabled(), setting.isDepartureSmsEnabled(),
				setting.isAbsenceSmsEnabled(), setting.isLatePaymentSmsEnabled(), setting.isFeeLockEnabled(),
				setting.getFeeLockDays(), setting.isAbsenceLockEnabled(), setting.getAbsenceLockCount(),
				grades.findAllByOrderByMinPercentageDesc().stream()
						.map(grade -> new SettingsResponse.Grade(grade.getGrade(), grade.getMinPercentage()))
						.toList());
	}

	private Institute currentInstitute() {
		return institutes.findById(TenantContext.require()).orElseThrow();
	}

	private InstituteSetting currentSetting() {
		return settings.findCurrent().orElseThrow();
	}
}
