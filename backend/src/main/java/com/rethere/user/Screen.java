package com.rethere.user;

/**
 * 방문 수를 세는 화면의 종류(#199). 어느 작품이나 여행이었는지는 받지 않는다. frontend/src/screens.ts와 같아야 한다.
 * 가입과 로그인, 약관, 운영 화면은 세지 않는다.
 */
enum Screen {
    HOME, WORKS, WORK, PLACE, MAP, SEARCH, REVIEW, REQUEST,
    TRIPS, TRIP_FORM, TRIP, SETTLEMENT, INVITE, SHARED_TRIP, TRIP_LOG,
    RECORDS, SAVED, NOTIFICATIONS, FRIENDS, ME, RULE, HELP
}
