package com.rethere.work;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface WorkRepository extends Repository<Work, Integer> {

    /** 목록에 보여줄 값. SQL의 place_count가 getPlaceCount로 이어진다. */
    interface WorkRow {
        Integer getId();

        String getTitle();

        String getType();

        Integer getYear();

        Integer getPlaceCount();
    }

    /**
     * 촬영지가 많은 순서의 작품. 장소와 촬영 사실이 모두 숨김이 아닌 것만 센다 (docs/11).
     * 보여줄 촬영지가 없는 작품은 뺀다. "0곳"으로 나오면 숨긴 곳이 있다고 짐작할 수 있다.
     */
    @Query(nativeQuery = true, value = """
            SELECT w.id, w.title, w.type, CAST(EXTRACT(YEAR FROM w.released_on) AS INTEGER) AS year,
                   CAST(COUNT(*) AS INTEGER) AS place_count
            FROM works w
            JOIN appearances a ON a.work_id = w.id AND a.visibility <> '숨김'
            JOIN places p ON p.id = a.place_id AND p.visibility <> '숨김'
            GROUP BY w.id
            ORDER BY place_count DESC, w.title, w.id
            """)
    List<WorkRow> findList();
}
