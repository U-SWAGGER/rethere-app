package com.rethere.notification;

/** 더할 때는 notifications 표의 CHECK도 새 V 파일로 바꾼다. */
public enum NotificationType {
    /** 대상은 여행 */
    REVIEW_REQUEST,
    /** 대상은 요청한 사용자 */
    FRIEND_REQUEST,
    /** 대상은 여행. 받은 사람이 수락하는 화면은 /trips/{여행 번호}/invite이다 */
    TRIP_INVITE,
    /** 대상은 여행 */
    TRIP_JOINED,
    /** 대상은 여행. 고칠 때마다 하나씩 쌓인다 */
    TRIP_EDITED,
    /** 대상은 여행. 만든 사람이 탈퇴해서 이어받았다. 탈퇴한 사람은 지워지므로 일으킨 사람이 없다 */
    TRIP_HANDED_OVER,
    /** 대상은 여행. 보기 링크로 들어온 사람이 편집을 요청했다. 만든 사람에게 간다 */
    EDIT_REQUESTED,
    /** 대상은 여행. 만든 사람이 편집 요청을 승인했다. 거절은 알리지 않는다 */
    EDIT_APPROVED,
    /** 대상은 작품 */
    ANNIVERSARY,
    /** 대상은 장소. 찾아 달라고 한 곳을 올렸다 */
    REQUEST_DONE,
    /** 대상은 찾기 요청. 올리지 않고 닫았다 */
    REQUEST_CLOSED,
    /** 대상은 소식. 동의한 사람에게만 가야 하므로 {@link NotificationSender#sendNews}로만 넣는다 */
    NEWS,
    /** 대상은 받는 사람. 새 소식을 받겠다고 한 것을 알려 준다. 온 때가 동의한 때다 */
    NEWS_AGREED
}
