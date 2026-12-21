package com.clinic.module.portal.controller;

import com.clinic.common.Result;
import com.clinic.module.hospital.dto.HospitalInfoDTO;
import com.clinic.module.portal.dto.PublicArticleDetailVO;
import com.clinic.module.portal.dto.PublicArticleSummaryVO;
import com.clinic.module.portal.dto.PublicDepartmentVO;
import com.clinic.module.portal.dto.PublicDoctorVO;
import com.clinic.module.portal.service.PublicPortalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/public")
public class PublicPortalController {
    private final PublicPortalService service;

    public PublicPortalController(PublicPortalService service) {
        this.service = service;
    }

    @GetMapping("/hospital")
    public Result<HospitalInfoDTO> hospital() {
        return Result.ok(service.hospital());
    }

    @GetMapping("/departments")
    public Result<List<PublicDepartmentVO>> departments() {
        return Result.ok(service.departments());
    }

    @GetMapping("/doctors")
    public Result<List<PublicDoctorVO>> doctors() {
        return Result.ok(service.doctors());
    }

    @GetMapping("/articles")
    public Result<List<PublicArticleSummaryVO>> articles(
            @RequestParam(required = false) String category) {
        return Result.ok(service.articles(category));
    }

    @GetMapping("/articles/{id}")
    public Result<PublicArticleDetailVO> article(@PathVariable Long id) {
        return Result.ok(service.article(id));
    }
}
