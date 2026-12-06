package cn.wisestar.research.resource;

import javax.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cn.wisestar.research.common.PageResult;
import cn.wisestar.research.common.R;
import cn.wisestar.research.resource.dto.ResourceSaveRequest;
import cn.wisestar.research.resource.dto.ResourceView;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/resources")
@RequiredArgsConstructor
public class ResourceController {

	private final ResourceService resourceService;

	@GetMapping
	public R<PageResult<ResourceView>> list(@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "20") long pageSize, @RequestParam(required = false) String category,
			@RequestParam(required = false) String subject, @RequestParam(required = false) String grade,
			@RequestParam(required = false) String keyword) {
		return R.ok(resourceService.list(current, pageSize, category, subject, grade, keyword));
	}

	@GetMapping("/{id}")
	public R<ResourceView> detail(@PathVariable String id) {
		return R.ok(resourceService.detail(id));
	}

	@PostMapping
	public R<ResourceView> create(@Valid @RequestBody ResourceSaveRequest request) {
		return R.ok(resourceService.create(request));
	}

	@PutMapping("/{id}")
	public R<ResourceView> update(@PathVariable String id, @Valid @RequestBody ResourceSaveRequest request) {
		return R.ok(resourceService.update(id, request));
	}

	@DeleteMapping("/{id}")
	public R<Void> delete(@PathVariable String id) {
		resourceService.delete(id);
		return R.ok(null);
	}

}
