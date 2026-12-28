package me.thirannikesh.classlink.service.impl.classes;

import java.util.Objects;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.classes.HallRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.HallResponse;
import me.thirannikesh.classlink.entity.classes.Hall;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.HallRepository;
import me.thirannikesh.classlink.service.classes.HallService;

@Service
@RequiredArgsConstructor
public class HallServiceImpl implements HallService {

	private final HallRepository halls;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<HallResponse> findAll(Pageable pageable) {
		return PageResponse.of(halls.findAll(pageable), HallServiceImpl::toResponse);
	}

	@Override
	@Transactional
	public HallResponse create(HallRequest request) {
		String name = request.name().trim();
		if (halls.existsByName(name)) {
			throw nameTaken();
		}
		Hall hall = new Hall();
		hall.setName(name);
		hall.setCapacity(request.capacity());
		return toResponse(halls.saveAndFlush(hall));
	}

	@Override
	@Transactional
	public HallResponse update(long id, HallRequest request) {
		Hall hall = halls.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("HALL_NOT_FOUND", "The hall was not found"));
		if (!Objects.equals(hall.getVersion(), request.version())) {
			throw new ConflictException("RECORD_CHANGED", "Someone else changed this record. Reload it and try again");
		}
		String name = request.name().trim();
		if (halls.existsByNameAndIdNot(name, id)) {
			throw nameTaken();
		}
		hall.setName(name);
		hall.setCapacity(request.capacity());
		return toResponse(halls.saveAndFlush(hall));
	}

	private static ConflictException nameTaken() {
		return new ConflictException("HALL_NAME_TAKEN", "Another hall already has this name");
	}

	private static HallResponse toResponse(Hall hall) {
		return new HallResponse(hall.getId(), hall.getVersion(), hall.getName(), hall.getCapacity());
	}
}
