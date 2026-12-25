package com.rethere.place;

import com.rethere.work.Work;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Set;
import org.hibernate.annotations.Formula;

/** 작품을 장소에서 찍었다는 사실. 보여주려면 {@code a.visible}과 {@code a.place.visible}이 모두 참이어야 한다. */
@Entity
@Table(name = "appearances")
public class Appearance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    private Work work;

    @ManyToOne(fetch = FetchType.LAZY)
    private Place place;

    private String checkIcon;
    private String notice;

    @Formula("(visibility <> '숨김')")
    private boolean visible;

    protected Appearance() {
    }

    public Integer getId() {
        return id;
    }

    public Work getWork() {
        return work;
    }

    public Place getPlace() {
        return place;
    }

    /** 확인 아이콘을 붙이는가. */
    public boolean isChecked() {
        return Set.of("자동", "관리자").contains(checkIcon);
    }

    /** 이 작품에만 맞는 안내. 위치를 공개하지 않는 장소에서는 내보내지 않는다. */
    public String getNotice() {
        return notice;
    }
}
