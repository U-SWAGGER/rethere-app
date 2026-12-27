package com.rethere.place;

import com.rethere.place.PlaceRepository.AliasRow;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 찾는 말과 장소를 맞춰 본다. 지도의 목록(#15)과 찾기(#16)가 함께 쓴다. */
final class PlaceText {

    private PlaceText() {
    }

    /** 띄어쓰기와 제어 문자를 빼고 소문자로 바꾼다. 제어 문자가 있으면 DB가 받지 않는다. */
    static String squash(String text) {
        return text.replaceAll("[\\s\\p{Z}\\p{Cc}]+", "").toLowerCase(Locale.ROOT);
    }

    /**
     * 장소의 이름, 별칭, 주소, 지역 가운데 하나에 word가 들어 있는지 본다. word는 squash한 말이다.
     * 공개하지 않는 주소는 getAddress가 null로 주고, 별칭은 findAllAliases가 주지 않으므로 걸리지 않는다.
     */
    static boolean matches(Place p, List<String> aliases, String word) {
        return Stream.concat(Stream.of(p.getName(), p.getAddress(), Regions.of(p.getAddress())), aliases.stream())
                .filter(Objects::nonNull).anyMatch(text -> squash(text).contains(word));
    }

    /** 장소 번호마다 별칭을 모은다. */
    static Map<Integer, List<String>> aliases(List<AliasRow> rows) {
        return rows.stream().collect(Collectors.groupingBy(AliasRow::getPlaceId,
                Collectors.mapping(AliasRow::getAlias, Collectors.toList())));
    }
}
