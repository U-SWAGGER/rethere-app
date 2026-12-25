package com.rethere.work;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 작품. 목록은 필요한 값만 SQL로 읽으므로 번호만 있다. 다른 칸은 쓰는 기능을 만들 때 더한다. */
@Entity
@Table(name = "works")
public class Work {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    protected Work() {
    }
}
