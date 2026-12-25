package com.rethere.work;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "works")
public class Work {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String title;
    private String type;
    private LocalDate releasedOn;

    // 순서를 정할 때만 쓴다. 화면에 숫자를 보여주지 않으므로 get 메서드를 두지 않는다
    private Integer yearlyViews;

    protected Work() {
    }

    public Integer getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    /** 드라마나 영화다. */
    public String getType() {
        return type;
    }

    /** 공개 연도. 모르면 null이다. */
    public Integer getYear() {
        return releasedOn == null ? null : releasedOn.getYear();
    }
}
