package me.thirannikesh.classlink.service.impl.institute;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.institute.InstituteProfileResponse;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.integration.storage.FileStorage;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.institute.LogoService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class LogoServiceImpl implements LogoService {

	private static final int MAX_BYTES = 1024 * 1024;
	private static final int MAX_SIDE = 2000;

	private final InstituteRepository institutes;
	private final FileStorage files;
	private final AuditService audit;
	private final TransactionTemplate transaction;

	@Override
	public Logo get() {
		return read(institutes.findById(TenantContext.require()).orElseThrow());
	}

	@Override
	public InstituteProfileResponse getProfile(String code) {
		Institute institute = findActive(code);
		return new InstituteProfileResponse(institute.getName(), institute.getLogoPath() != null);
	}

	@Override
	public Logo getPublic(String code) {
		return read(findActive(code));
	}

	private Institute findActive(String code) {
		return institutes.findByCode(code.trim().toLowerCase(Locale.ROOT))
				.filter(institute -> institute.getStatus() == InstituteStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("INSTITUTE_NOT_FOUND", "The institute was not found"));
	}

	private Logo read(Institute institute) {
		String path = institute.getLogoPath();
		if (path == null) {
			throw new ResourceNotFoundException("NO_LOGO", "This institute has no logo");
		}
		return new Logo(path.endsWith(".png") ? "image/png" : "image/jpeg", files.read(path));
	}

	@Override
	public void replace(byte[] image) {
		String extension = check(image);
		String path = files.save(TenantContext.require(), "logo", extension, image);
		String oldPath;
		try {
			oldPath = change(path);
		} catch (RuntimeException ex) {
			files.delete(path);
			throw ex;
		}
		if (oldPath != null) {
			files.delete(oldPath);
		}
	}

	@Override
	public void remove() {
		String oldPath = change(null);
		if (oldPath != null) {
			files.delete(oldPath);
		}
	}

	/** Saves the new path and returns the old one, whose file is deleted only after the commit. */
	private String change(String newPath) {
		return transaction.execute(status -> {
			Institute institute = institutes.findById(TenantContext.require()).orElseThrow();
			String oldPath = institute.getLogoPath();
			if (oldPath != null || newPath != null) {
				institute.setLogoPath(newPath);
				audit.record(AuditAction.SETTINGS_CHANGED, "institute", institute.getId(), null,
						Map.of("logo", newPath == null ? "REMOVED" : "UPDATED"), null);
			}
			return oldPath;
		});
	}

	/** Reads the image itself, because the file name and type sent by a browser can be wrong. */
	private static String check(byte[] image) {
		if (image.length > MAX_BYTES) {
			throw new BusinessRuleException("LOGO_TOO_LARGE", "The logo can be at most 1 MB");
		}
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (readers.hasNext()) {
				ImageReader reader = readers.next();
				try {
					reader.setInput(input, true, true);
					String format = reader.getFormatName().toLowerCase();
					// The size is checked first, since a small file can unpack to a huge picture.
					if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
						throw new BusinessRuleException("LOGO_TOO_LARGE",
								"The logo can be at most 2000 pixels on each side");
					}
					BufferedImage picture = reader.read(0);
					if (picture != null && format.equals("png")) {
						return "png";
					}
					if (picture != null && format.equals("jpeg")) {
						return "jpg";
					}
				} finally {
					reader.dispose();
				}
			}
		} catch (IOException | IllegalArgumentException | IndexOutOfBoundsException ex) {
			// A damaged picture is reported in the same way as a file that is not a picture.
		}
		throw new BusinessRuleException("INVALID_LOGO", "The logo must be a PNG or JPEG picture");
	}
}
