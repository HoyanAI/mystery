package org.dromara.gs.review.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.review.domain.vo.GsReviewSubmissionVo;
import org.dromara.gs.review.service.GsReviewSubmissionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 审核详情中的历次提交只读入口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/gs/review/tasks")
public class GsReviewSubmissionController {
    private final GsReviewSubmissionService service;

    @SaCheckPermission("gs:review:query")
    @GetMapping("/{taskId}/submissions")
    public R<List<GsReviewSubmissionVo>> list(@PathVariable Long taskId) {
        return R.ok(service.list(taskId));
    }
}
