import type { Notification } from '@/shared/api';

/** 알림의 글과, 눌렀을 때 갈 주소. 여행 번호나 작품 번호는 targetId에 있다 */
export function notificationText({ type, targetId, title, logKey, note, path, actorName }: Notification): {
  title: string;
  note: string;
  to: string;
} {
  switch (type) {
    case 'FRIEND_REQUEST':
      return { title: `${actorName} 님이 친구 요청을 보냈어요`, note: '받은 요청에서 수락할 수 있어요', to: '/friends' };
    case 'TRIP_INVITE':
      return {
        title: `${actorName} 님이 ‘${title}’에 초대했어요`,
        note: '수락하면 일정을 함께 고칠 수 있어요',
        to: `/trips/${targetId}/invite`,
      };
    case 'TRIP_JOINED':
      return {
        title: `${actorName} 님이 ‘${title}’의 일행이 됐어요`,
        note: '이제 일정을 함께 고칠 수 있어요',
        to: `/trips/${targetId}`,
      };
    case 'TRIP_EDITED':
      return { title: `${actorName} 님이 ‘${title}’ 일정을 고쳤어요`, note: '바뀐 일정을 확인해 보세요', to: `/trips/${targetId}` };
    case 'TRIP_HANDED_OVER':
      return {
        title: `‘${title}’ 여행을 이어받았어요`,
        note: '만든 사람이 탈퇴해서 이제 일행을 초대하고 여행을 지울 수 있어요',
        to: `/trips/${targetId}`,
      };
    case 'EDIT_REQUESTED':
      return {
        title: `${actorName} 님이 ‘${title}’ 편집을 요청했어요`,
        note: '승인하면 일정을 함께 수정하고 정산과 메모도 볼 수 있어요',
        to: `/trips/${targetId}?tab=mem`,
      };
    case 'EDIT_APPROVED':
      return {
        title: `${actorName} 님이 ‘${title}’ 편집 요청을 승인했어요`,
        note: '이제 일행이에요. 일정을 함께 수정해 보세요',
        to: `/trips/${targetId}`,
      };
    case 'REVIEW_REQUEST':
      return { title: `‘${title}’, 어땠나요?`, note: '다녀왔다면 지금 모습을 알려 주세요', to: `/logs/${logKey}` };
    case 'ANNIVERSARY':
      return { title: `‘${title}’ 기념일이에요`, note: '그 장소들은 지금 어떤 모습일까요?', to: `/works/${targetId}` };
    case 'REQUEST_DONE':
      return { title: '찾아 달라고 한 장소를 지도에 올렸어요', note: title ?? '', to: `/places/${targetId}` };
    case 'REQUEST_CLOSED':
      return { title: `‘${title}’ 찾기 요청을 마쳤어요`, note: '올리지 못한 까닭을 내 정보에서 볼 수 있어요', to: '/me' };
    // 광고는 앞에 (광고)를 적는다 (정보통신망법 시행령 별표 6)
    case 'NEWS':
      return { title: `(광고) ${title}`, note: note ?? '', to: path ?? '/' };
    case 'NEWS_AGREED':
      return { title: '새 소식 받기에 동의했어요', note: 'U-SWAGGER 팀이 보내요. 내 정보에서 언제든 끌 수 있어요', to: '/me' };
  }
}

/** 오늘 온 것과 지난 것으로 나눈다. 오늘은 보는 사람의 날짜다. 순서는 그대로 둔다 */
export function byDay<N extends { at: string }>(list: N[], now = new Date()): { today: N[]; past: N[] } {
  const isToday = (n: N) => new Date(n.at).toDateString() === now.toDateString();
  return { today: list.filter(isToday), past: list.filter((n) => !isToday(n)) };
}
