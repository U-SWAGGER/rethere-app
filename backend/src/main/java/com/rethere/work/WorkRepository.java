package com.rethere.work;

import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface WorkRepository extends Repository<Work, Integer> {

    String WHERE = """
            WHERE a.visible AND p.visible
            AND LOCATE(:name, LOWER(REPLACE(w.title, ' ', ''))) > 0
            AND (:type = '' OR w.type = :type)
            AND (:anyTime = true OR w.releasedOn BETWEEN :from AND :to)
            """;

    interface WorkRow {
        Work getWork();

        Integer getPlaceCount();
    }

    /**
     * 조건에 맞는 작품. 보여도 되는 촬영지만 센다.
     * 보여줄 촬영지가 없는 작품은 뺀다. "0곳"으로 나오면 숨긴 곳이 있다고 짐작할 수 있다.
     * name은 공백을 뺀 소문자이고, name과 type은 비우면 거르지 않는다. 기간을 정하면 공개일을 모르는 작품은 빠진다.
     * sort는 places, new, old, title이다. 공개일을 모르면 맨 뒤이고, 같으면 이름 순서다.
     */
    @Query(value = """
            SELECT w AS work, CAST(COUNT(a) AS Integer) AS placeCount
            FROM Appearance a JOIN a.work w JOIN a.place p
            """ + WHERE + """
            GROUP BY w
            ORDER BY
              CASE WHEN :sort = 'places' THEN COUNT(a) END DESC NULLS LAST,
              CASE WHEN :sort = 'new' THEN w.releasedOn END DESC NULLS LAST,
              CASE WHEN :sort = 'old' THEN w.releasedOn END ASC NULLS LAST,
              w.title, w.id
            """, countQuery = "SELECT COUNT(DISTINCT w) FROM Appearance a JOIN a.work w JOIN a.place p " + WHERE)
    Page<WorkRow> findList(String name, String type, boolean anyTime, LocalDate from, LocalDate to, String sort,
            Pageable page);
}
