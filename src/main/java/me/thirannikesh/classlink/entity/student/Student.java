package me.thirannikesh.classlink.entity.student;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.account.UserAccount;

/** Students who leave become inactive and are never deleted (STU-9). */
@Getter
@Setter
@Entity
@Table(name = "student")
public class Student extends TenantEntity {

	@Column(nullable = false, updatable = false)
	private String studentNo;

	@Column(nullable = false)
	private String fullName;

	@Column(nullable = false)
	private LocalDate dateOfBirth;

	@Enumerated(EnumType.STRING)
	@Column(columnDefinition = "varchar(20)")
	private Gender gender;

	@Column(nullable = false)
	private String school;

	@Column(nullable = false)
	private int grade;

	@Column(nullable = false)
	private String address;

	private String mobile;

	/** Null only while the record is being created. */
	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private UserAccount user;

	/** The parent, or the adult student, who agreed to the use of this data (NFR-6). */
	@Column(nullable = false, updatable = false)
	private String consentBy;

	@Column(nullable = false, updatable = false)
	private Instant consentAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private StudentStatus status = StudentStatus.ACTIVE;

	@BatchSize(size = 100)
	@OrderBy("id")
	@OneToMany(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<StudentParent> parents = new ArrayList<>();

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
