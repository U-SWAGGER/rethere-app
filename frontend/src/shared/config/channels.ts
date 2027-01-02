// 우리가 올린 링크에 붙이는 꼬리표(#266). 주소 뒤에 ?c=threads처럼 적는다. 미리보기 페이지와 같은 이름을 쓴다.
// 앞의 이름은 backend의 Channel.java와 같아야 하고, 가운데는 관리자 화면에 보여준다. 여기에 없는 꼬리표는 버린다
export const CHANNELS = {
  THREADS: ['스레드', 'threads'],
  INSTA: ['인스타그램 프로필', 'insta'],
  STORY: ['인스타그램 스토리', 'story'],
  CAFE: ['커뮤니티', 'cafe'],
  FRIEND: ['지인', 'friend'],
} as const;

export type Channel = keyof typeof CHANNELS;

export const channelOf = (tag: string | null): Channel | undefined =>
  (Object.keys(CHANNELS) as Channel[]).find((channel) => CHANNELS[channel][1] === tag);
