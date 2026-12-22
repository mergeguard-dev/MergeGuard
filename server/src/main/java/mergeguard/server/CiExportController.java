package mergeguard.server;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 프로젝트 화면의 "CI용 파일 받기". 읽기만 하고 이 PC의 어디에도 쓰지 않는다(저장소에 쓰는 것은 터미널의 export). */
@RestController
@RequestMapping("/api")
class CiExportController {
    private final ProjectRegistry projects;
    private final CustomProjects custom;

    CiExportController(ProjectRegistry projects, CustomProjects custom) {
        this.projects = projects;
        this.custom = custom;
    }

    /** 저장소에 둘 파일의 경로와 내용. 준비가 덜 됐으면 409 EXPORT_NOT_READY와 이유. */
    @GetMapping("/projects/{id}/export")
    CiExport.Bundle export(@PathVariable String id) {
        ProjectRegistry.Project p = projects.find(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                "UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다: " + id));
        return CiExport.build(custom, p, Install.version(Install.app()));
    }
}
