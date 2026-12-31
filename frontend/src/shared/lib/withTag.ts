// "민지 #K7M2QX". 태그는 닉네임이 같은 사람을 구분한다. 이름만 적은 사람과 탈퇴한 사람은 태그가 없다
export const withTag = (name: string, tag?: string) => (tag ? `${name} #${tag}` : name);
