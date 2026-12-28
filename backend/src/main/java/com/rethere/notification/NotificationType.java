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
    /** 대상은 작품 */
    ANNIVERSARY
}
