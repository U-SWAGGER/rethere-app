package com.rethere.work;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface WorkRepository extends Repository<Work, Integer> {

    interface WorkRow {
        Work getWork();

        Integer getPlaceCount();
    }

    /**
     * 촬영지가 많은 순서의 작품. 보여도 되는 촬영지만 센다.
     * 보여줄 촬영지가 없는 작품은 뺀다. "0곳"으로 나오면 숨긴 곳이 있다고 짐작할 수 있다.
     */
    @Query("""
            SELECT w AS work, CAST(COUNT(a) AS Integer) AS placeCount
            FROM Appearance a JOIN a.work w JOIN a.place p
            WHERE a.visible AND p.visible
            GROUP BY w
            ORDER BY COUNT(a) DESC, w.title, w.id
            """)
    List<WorkRow> findList();
}
