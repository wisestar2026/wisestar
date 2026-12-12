package cn.wisestar.research.dashboard;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import cn.wisestar.research.common.R;
import cn.wisestar.research.dashboard.dto.DashboardOverview;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {

	private final DashboardService dashboardService;

	@GetMapping("/overview")
	public R<DashboardOverview> overview() {
		return R.ok(dashboardService.overview());
	}

}
