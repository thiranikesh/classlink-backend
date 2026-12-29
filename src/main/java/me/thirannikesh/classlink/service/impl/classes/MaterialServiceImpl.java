package me.thirannikesh.classlink.service.impl.classes;

import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.classes.MaterialCreateRequest;
import me.thirannikesh.classlink.dto.request.classes.MaterialUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.MaterialResponse;
import me.thirannikesh.classlink.dto.response.classes.MyClassResponse;
import me.thirannikesh.classlink.entity.classes.Material;
import me.thirannikesh.classlink.entity.classes.MaterialType;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.integration.storage.FileStorage;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.classes.MaterialRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.classes.MaterialService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Files are read and written outside a transaction, so a slow disk never holds a database connection. */
@Service
@RequiredArgsConstructor
public class MaterialServiceImpl implements MaterialService {

	private final MaterialRepository materials;
	private final TuitionClassRepository classes;
	private final EnrolmentRepository enrolments;
	private final FileStorage files;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public List<MyClassResponse> findMyClasses(CurrentUser user) {
		List<TuitionClass> found = switch (user.role()) {
			case TEACHER -> classes.findByTeacher(user.id());
			case STUDENT -> classes.findByStudent(user.id(), LocalDates.today(clock));
			default -> List.of();
		};
		return found.stream().map(one -> new MyClassResponse(one.getId(), one.getName(), one.getSubject(),
				one.getGrade(), one.getTeacher().getFullName(), one.getStatus())).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<MaterialResponse> findByClass(CurrentUser user, long classId, Pageable pageable) {
		findClass(user, classId);
		// Always newest first, whatever order the request asks for.
		return PageResponse.of(materials.findByTuitionClassIdOrderByCreatedAtDescIdDesc(classId,
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())), MaterialServiceImpl::toResponse);
	}

	@Override
	public MaterialResponse create(CurrentUser user, long classId, MaterialCreateRequest request, Upload file) {
		String link = textOrNull(request.link());
		if ((file == null) == (link == null)) {
			throw new BusinessRuleException("FILE_OR_LINK", "Add either a file or a link");
		}
		Material material = new Material();
		material.setTitle(request.title().trim());
		material.setTopic(textOrNull(request.topic()));
		material.setDescription(textOrNull(request.description()));
		if (file == null) {
			material.setType(MaterialType.LINK);
			material.setLink(checkLink(link));
			return save(user, classId, material);
		}
		MaterialType type = MaterialFiles.typeOf(file.name(), file.content());
		material.setType(type);
		material.setFileName(MaterialFiles.cleanName(file.name(), type));
		material.setFileSize((long) file.content().length);
		// Checked before writing, so that nobody fills the disk through a class that is not theirs.
		transaction.executeWithoutResult(status -> findClass(user, classId));
		String path = files.save(TenantContext.require(), "materials", type.getExtension(), file.content());
		material.setFilePath(path);
		try {
			return save(user, classId, material);
		} catch (RuntimeException ex) {
			// With an ID the record was written, and only the commit is unclear. A spare file is better than a lost one.
			if (material.getId() == null) {
				files.delete(path);
			}
			throw ex;
		}
	}

	@Override
	@Transactional
	public MaterialResponse update(CurrentUser user, long id, MaterialUpdateRequest request) {
		Material material = find(user, id);
		if (!Objects.equals(material.getVersion(), request.version())) {
			throw new ConflictException("RECORD_CHANGED", "Someone else changed this record. Reload it and try again");
		}
		material.setTitle(request.title().trim());
		material.setTopic(textOrNull(request.topic()));
		material.setDescription(textOrNull(request.description()));
		return toResponse(materials.saveAndFlush(material));
	}

	@Override
	public void delete(CurrentUser user, long id) {
		String path = transaction.execute(status -> {
			Material material = find(user, id);
			materials.delete(material);
			return material.getFilePath();
		});
		// Only after the commit, so a failed change never leaves a record without its file.
		if (path != null) {
			files.delete(path);
		}
	}

	@Override
	public Download download(CurrentUser user, long id) {
		Material material = transaction.execute(status -> find(user, id));
		if (material.getFilePath() == null) {
			throw notFound();
		}
		try {
			return new Download(material.getFileName(), material.getType().getContentType(),
					files.read(material.getFilePath()));
		} catch (UncheckedIOException ex) {
			// Someone may have deleted the material just now.
			if (!Boolean.TRUE.equals(transaction.execute(status -> materials.existsById(id)))) {
				throw notFound();
			}
			throw ex;
		}
	}

	private MaterialResponse save(CurrentUser user, long classId, Material material) {
		return transaction.execute(status -> {
			material.setTuitionClass(findClass(user, classId));
			return toResponse(materials.saveAndFlush(material));
		});
	}

	private Material find(CurrentUser user, long id) {
		return materials.findById(id).filter(material -> mayOpen(user, material.getTuitionClass()))
				.orElseThrow(MaterialServiceImpl::notFound);
	}

	private TuitionClass findClass(CurrentUser user, long classId) {
		return classes.findById(classId).filter(found -> mayOpen(user, found))
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	/** Who may also change materials is decided by role in the controller. */
	private boolean mayOpen(CurrentUser user, TuitionClass tuitionClass) {
		return switch (user.role()) {
			case OWNER, OFFICE -> true;
			case TEACHER -> tuitionClass.getTeacher().getId() == user.id();
			case STUDENT -> enrolments.attends(user.id(), tuitionClass, LocalDates.today(clock));
			default -> false;
		};
	}

	/** Only web addresses, because a link such as javascript: would run in the reader's browser. */
	private static String checkLink(String link) {
		try {
			URI address = new URI(link);
			boolean isWeb = "https".equalsIgnoreCase(address.getScheme()) || "http".equalsIgnoreCase(address.getScheme());
			if (isWeb && address.getHost() != null && address.getUserInfo() == null) {
				return link;
			}
		} catch (URISyntaxException ex) {
			// Reported in the same way as an address of another kind.
		}
		throw new BusinessRuleException("INVALID_LINK", "Enter a full web address, such as https://example.com");
	}

	private static String textOrNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	private static ResourceNotFoundException notFound() {
		return new ResourceNotFoundException("MATERIAL_NOT_FOUND", "The material was not found");
	}

	private static MaterialResponse toResponse(Material material) {
		return new MaterialResponse(material.getId(), material.getVersion(), material.getTitle(), material.getTopic(),
				material.getDescription(), material.getType(), material.getFileName(), material.getFileSize(),
				material.getLink(), material.getCreatedAt());
	}
}
