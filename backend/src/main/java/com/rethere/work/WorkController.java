package com.rethere.work;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WorkController {

    private final WorkRepository works;

    WorkController(WorkRepository works) {
        this.works = works;
    }

    /** 목록은 배열을 그대로 주지 않고 items에 담는다. 쪽 번호 같은 값을 나중에 더할 수 있다. */
    record WorkList(List<WorkItem> items) {
    }

    /** type은 드라마나 영화다. year는 공개 연도이고, 모르면 null이다. */
    record WorkItem(Integer id, String title, String type, Integer year, Integer placeCount) {
    }

    @GetMapping("/api/works")
    WorkList list() {
        return new WorkList(works.findList().stream()
                .map(row -> item(row.getWork(), row.getPlaceCount()))
                .toList());
    }

    private static WorkItem item(Work w, Integer placeCount) {
        return new WorkItem(w.getId(), w.getTitle(), w.getType(), w.getYear(), placeCount);
    }
}
