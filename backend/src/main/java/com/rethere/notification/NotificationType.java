package com.rethere.notification;

/** 더할 때는 notifications 표의 CHECK도 새 V 파일로 바꾼다. */
public enum NotificationType {
    /** 대상은 여행 */
    REVIEW_REQUEST,
    /** 대상은 요청한 사용자 */
    FRIEND_REQUEST,
    /** 대상은 여행 */
    TRIP_INVITE,
    /** 대상은 여행 */
    TRIP_JOINED,
    /** 대상은 작품 */
    ANNIVERSARY
}
