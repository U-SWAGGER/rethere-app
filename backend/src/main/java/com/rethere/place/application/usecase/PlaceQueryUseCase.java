package com.rethere.place.application.usecase;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 다른 컨텍스트가 장소를 묻는 문. */
public interface PlaceQueryUseCase {

    /** 숨긴 장소는 없는 번호와 똑같이 비어 있다. */
    Optional<PlaceView> findVisible(int id);

    /** 숨긴 장소는 빠진다. */
    List<PlaceView> findAllVisible(Collection<Integer> ids);

    /** 이 장소들에서 찍은 작품. 숨긴 촬영 사실은 빠지고, 작품의 번호 순서다. 장소를 숨겼는지는 보지 않으므로 보이는 장소만 넘긴다. */
    List<PlaceWorkView> works(Collection<Integer> placeIds);

    /** 숨긴 장소의 이름도 준다. 관리자에게만 보여준다. */
    List<PlaceLabelView> labels(Collection<Integer> ids);

    /**
     * @param visitState OPEN, WAITING, BLOCKED, GONE 가운데 하나
     * @param latitude 위치를 공개하지 않으면 longitude와 함께 null이다
     * @param locationOpen 정확한 위치를 알려도 되는가. 거짓이면 글과 사진도 내보내지 않는다 (docs/11)
     */
    record PlaceView(int id, String name, String visitState, String access, BigDecimal latitude, BigDecimal longitude,
            boolean locationOpen) {
    }

    record PlaceWorkView(int placeId, int workId, String title) {
    }

    /** @param open 장소 화면이 열리는가. 숨겼거나, 위치를 공개하지 않는데 안내가 없으면 거짓이다 */
    record PlaceLabelView(int id, String name, boolean open) {
    }
}
