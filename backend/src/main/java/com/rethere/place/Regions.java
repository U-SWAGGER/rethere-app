package com.rethere.place;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 주소의 맨 앞에서 지역 이름을 짧게 얻는다. 화면에 보여줄 순서대로 적었다. */
final class Regions {

    private static final Map<String, String> SHORT = new LinkedHashMap<>();

    static {
        for (String name : List.of("서울", "인천", "경기", "강원", "대전", "세종", "충북", "충남", "대구", "경북", "부산", "울산",
                "경남", "광주", "전북", "전남", "제주")) {
            SHORT.put(name, name);
        }
        SHORT.putAll(Map.of("충청북", "충북", "충청남", "충남", "경상북", "경북", "경상남", "경남", "전라북", "전북", "전라남", "전남"));
    }

    private Regions() {
    }

    /** 주소가 없거나 모르는 지역이면 null이다. */
    static String of(String address) {
        return address == null ? null : SHORT.entrySet().stream().filter(e -> address.startsWith(e.getKey()))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    /** 있는 지역만 순서대로 준다. */
    static List<String> inOrder(List<String> found) {
        return SHORT.values().stream().distinct().filter(found::contains).toList();
    }
}
